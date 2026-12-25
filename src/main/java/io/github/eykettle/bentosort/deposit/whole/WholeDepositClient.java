package io.github.eykettle.bentosort.deposit.whole;

import io.github.eykettle.bentosort.deposit.DifferentialDepositPolicy;
import io.github.eykettle.bentosort.deposit.WholeDepositPlanner;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Serializes native menu intents, not clicks or speculative client inventory changes. */
public final class WholeDepositClient {
    private static final System.Logger LOGGER = System.getLogger(WholeDepositClient.class.getName());
    private static final int MAX_WAIT_TICKS = 100;

    public record OperationSettings(LayoutSettings layout,
            DifferentialDepositPolicy.Options options, boolean guardBundles) {
        public OperationSettings {
            Objects.requireNonNull(layout, "layout");
            Objects.requireNonNull(options, "options");
        }
    }

    /** Calls share the original transfer's ordered stream; offers follow its native full sync. */
    public interface Transport {
        boolean available();
        void hello(WholeDepositWire.Hello hello);
        void submit(WholeDepositWire.Request request);
    }

    public interface Protection {
        FrozenCells frozen(WholeDepositSnapshot snapshot, boolean enabled);
        boolean protects(ItemStack incoming, boolean enabled);
    }

    public interface Observer {
        void local(WholeDepositPlanner.Result result);
        void completed(WholeDepositWire.Reply reply);
        void cancelled();
    }

    private enum Phase {
        UNAVAILABLE, OFFER, READY, REPLY, STOCK, REFRESH
    }

    private final Player player;
    private final Supplier<AbstractContainerMenu> currentMenu;
    private final Transport transport;
    private final Protection protection;
    private final Observer observer;
    private final ArrayDeque<Pending> queue = new ArrayDeque<>();
    private AbstractContainerMenu menu;
    private WholeDepositView view;
    private Phase phase = Phase.UNAVAILABLE;
    private long nextTicket = 1;
    private long ticket;
    private long epoch;
    private long sequence = 1;
    private Pending active;
    private WholeDepositWire.Request inFlight;
    private WholeDepositWire.Reply receipt;
    private boolean draining;
    private int waitingTicks;

    public WholeDepositClient(Player player, Supplier<AbstractContainerMenu> currentMenu,
            Transport transport, Protection protection, Observer observer) {
        this.player = Objects.requireNonNull(player, "player");
        this.currentMenu = Objects.requireNonNull(currentMenu, "currentMenu");
        this.transport = Objects.requireNonNull(transport, "transport");
        this.protection = Objects.requireNonNull(protection, "protection");
        this.observer = Objects.requireNonNull(observer, "observer");
    }

    public void open(AbstractContainerMenu menu) {
        Objects.requireNonNull(menu, "menu");
        cancel();
        try {
            if (currentMenu.get() != menu || player.containerMenu != menu || !transport.available()) {
                return;
            }
            Optional<WholeDepositView> opened = WholeDepositView.open(menu, player);
            if (opened.isEmpty()) {
                return;
            }
            this.menu = menu;
            view = opened.get();
            if (beginOffer(false)) {
                transport.hello(new WholeDepositWire.Hello(menu.containerId, ticket));
            }
        } catch (RuntimeException failure) {
            fail(failure);
        }
    }

    /** False leaves an unclaimed input to its existing client-only or legacy route. */
    public boolean shift(int sourceSlot, boolean eligibleShift,
            OperationSettings settings, Runnable original) {
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(original, "original");
        boolean claimed = false;
        try {
            if (!current()) {
                cancel();
                return false;
            }
            if (!menu.getCarried().isEmpty()) {
                return false;
            }
            Optional<DifferentialDepositPolicy.Attempt> attempt = DifferentialDepositPolicy.begin(
                    settings.layout().depositMode(), settings.options(), eligibleShift,
                    epoch > 0 && phase != Phase.UNAVAILABLE && transport.available());
            if (attempt.isEmpty()) {
                return false;
            }
            Optional<Slot> source = view.source(sourceSlot);
            if (source.isEmpty()) {
                return false;
            }
            claimed = true;
            queue.addLast(new Pending(sourceSlot, source.get().getItem().copy(), settings,
                    original, attempt.get()));
            drain();
        } catch (RuntimeException failure) {
            fail(failure);
        }
        return claimed;
    }

    public void offered(WholeDepositWire.Offer offer) {
        Objects.requireNonNull(offer, "offer");
        if ((phase != Phase.OFFER && phase != Phase.REFRESH) || menu == null
                || offer.containerId() != menu.containerId || offer.ticket() != ticket) {
            return;
        }
        try {
            if (!current() || offer.epoch() == 0 || !offer.slots().equals(view.slots())) {
                cancel();
                return;
            }
            epoch = offer.epoch();
            sequence = 1;
            active = null;
            phase = Phase.READY;
            drain();
        } catch (RuntimeException failure) {
            fail(failure);
        }
    }

    public void replied(WholeDepositWire.Reply reply) {
        Objects.requireNonNull(reply, "reply");
        if (phase != Phase.REPLY || inFlight == null
                || reply.containerId() != inFlight.containerId() || reply.epoch() != inFlight.epoch()
                || reply.sequence() != inFlight.sequence() || reply.sourceSlot() != inFlight.sourceSlot()) {
            return;
        }
        if (reply.after().isEmpty() || (reply.status() != WholeDepositWire.Status.APPLIED
                && reply.status() != WholeDepositWire.Status.STALE_STOCK
                && reply.status() != WholeDepositWire.Status.INVALID_PLAN)) {
            // An unconfirmed write can invalidate the server session. Discard
            // old inputs and negotiate a new one for future gestures.
            open(menu);
            return;
        }
        receipt = reply;
        waitingTicks = 0;
        phase = Phase.STOCK;
        observeMenu();
    }

    public void update() {
        Pending waiting = active;
        observeMenu();
        // Count only client ticks. A later menu change can permanently supersede
        // a receipt, so a missing confirmation must not block future deposits.
        if (waiting != null && active == waiting && ++waitingTicks >= MAX_WAIT_TICKS) {
            open(menu);
        }
    }

    private void observeMenu() {
        if (phase == Phase.UNAVAILABLE) {
            return;
        }
        try {
            if (!current() || !transport.available()) {
                cancel();
                return;
            }
            if (phase == Phase.STOCK) {
                Optional<WholeDepositView> live = WholeDepositView.open(menu, player);
                if (live.isEmpty() || !view.sameStructure(live.get())) {
                    cancel();
                    return;
                }
                if (!WholeDepositWire.same(receipt.after().orElseThrow(),
                        live.get().read(inFlight.sourceSlot()))) {
                    return;
                }
                WholeDepositWire.Reply completed = receipt;
                active = null;
                inFlight = null;
                receipt = null;
                phase = Phase.READY;
                observer.completed(completed);
            }
            drain();
        } catch (RuntimeException failure) {
            fail(failure);
        }
    }

    public void cancel() {
        boolean hadInputs = active != null || !queue.isEmpty();
        if (active != null) {
            active.attempt.cancel();
        }
        for (Pending input : queue) {
            input.attempt.cancel();
        }
        queue.clear();
        active = null;
        inFlight = null;
        receipt = null;
        menu = null;
        view = null;
        epoch = 0;
        phase = Phase.UNAVAILABLE;
        if (hadInputs) {
            observer.cancelled();
        }
    }

    public boolean idle() {
        return active == null && queue.isEmpty()
                && (phase == Phase.READY || phase == Phase.UNAVAILABLE);
    }

    private boolean current() {
        return menu != null && currentMenu.get() == menu && player.containerMenu == menu;
    }

    private boolean beginOffer(boolean refresh) {
        if (nextTicket == Long.MAX_VALUE) {
            cancel();
            return false;
        }
        ticket = nextTicket++;
        phase = refresh ? Phase.REFRESH : Phase.OFFER;
        return true;
    }

    private void drain() {
        if (draining) {
            return;
        }
        draining = true;
        try {
            while (phase == Phase.READY && !queue.isEmpty()) {
                if (!current()) {
                    cancel();
                    return;
                }
                active = queue.removeFirst();
                waitingTicks = 0;
                Pending input = active;
                Optional<WholeDepositSnapshot> read = WholeDepositSnapshot.read(menu, player, input.sourceSlot);
                if (read.isEmpty() || !read.get().sameStructure(view)) {
                    cancel();
                    return;
                }
                WholeDepositSnapshot snapshot = read.get();
                FrozenCells frozen = protection.frozen(snapshot, input.settings.guardBundles());
                WholeDepositPlanner.Result result = !snapshot.incoming().isEmpty()
                        && !ItemStack.matches(input.source, snapshot.incoming())
                        ? new WholeDepositPlanner.Result.Refused(WholeDepositPlanner.Reason.INVALID_INPUT)
                        : WholeDepositPlanner.plan(snapshot.input(input.settings.layout(), frozen,
                                protection.protects(snapshot.incoming(), input.settings.guardBundles())));
                if (active != input || !current()) {
                    input.attempt.cancel();
                    cancel();
                    return;
                }
                input.attempt.complete(result, actions(input, snapshot, frozen));
            }
        } catch (RuntimeException failure) {
            fail(failure);
        } finally {
            draining = false;
        }
    }

    private DifferentialDepositPolicy.Actions actions(Pending input,
            WholeDepositSnapshot snapshot, FrozenCells frozen) {
        return new DifferentialDepositPolicy.Actions() {
            @Override
            public void submit(WholeDepositPlanner.Plan plan) {
                if (sequence == Long.MAX_VALUE) {
                    cancel();
                    return;
                }
                inFlight = new WholeDepositWire.Request(menu.containerId, epoch, sequence++,
                        input.sourceSlot, snapshot.stock(), target(plan), mask(frozen));
                phase = Phase.REPLY;
                transport.submit(inFlight);
            }

            @Override
            public void capacity(WholeDepositPlanner.Result.Capacity result) {
                local(result);
            }

            @Override
            public void original() {
                if (!beginOffer(true)) {
                    return;
                }
                long refreshTicket = ticket;
                input.original.run();
                if (current() && phase == Phase.REFRESH && ticket == refreshTicket) {
                    transport.hello(new WholeDepositWire.Hello(menu.containerId, ticket));
                }
            }

            @Override
            public void refuse(WholeDepositPlanner.Result result) {
                local(result);
            }
        };
    }

    private void local(WholeDepositPlanner.Result result) {
        active = null;
        observer.local(result);
    }

    private static List<WholeDepositWire.Target> target(WholeDepositPlanner.Plan plan) {
        Map<StackKey, Integer> references = new HashMap<>();
        List<SlotState> before = plan.storageBefore();
        for (int cell = 0; cell < before.size(); cell++) {
            if (before.get(cell).isOccupied()) {
                references.putIfAbsent(before.get(cell).item(), cell);
            }
        }
        references.putIfAbsent(plan.sourceBefore().item(), before.size());
        List<WholeDepositWire.Target> target = new ArrayList<>();
        for (SlotState cell : plan.target().cells()) {
            if (!cell.isOccupied()) {
                target.add(new WholeDepositWire.Target(-1, 0));
            } else {
                Integer reference = references.get(cell.item());
                if (reference == null) {
                    throw new IllegalStateException("Canonical target contains cargo absent from its read set");
                }
                target.add(new WholeDepositWire.Target(reference, cell.count()));
            }
        }
        return List.copyOf(target);
    }

    private static long mask(FrozenCells frozen) {
        long mask = 0;
        for (int cell : frozen.indices()) {
            mask |= 1L << cell;
        }
        return mask;
    }

    private void fail(RuntimeException failure) {
        LOGGER.log(System.Logger.Level.WARNING, "Cannot confirm whole-deposit client input", failure);
        cancel();
    }

    private record Pending(int sourceSlot, ItemStack source, OperationSettings settings,
            Runnable original, DifferentialDepositPolicy.Attempt attempt) {}
}
