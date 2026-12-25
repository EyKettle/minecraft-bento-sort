package io.github.eykettle.bentosort.deposit.whole;

import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.stacks.GameStacks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A per-player native session; it never computes another layout or trusts destination cargo. */
public final class WholeDepositServer {
    private static final System.Logger LOGGER = System.getLogger(WholeDepositServer.class.getName());
    // A delayed request cannot acquire the same epoch after a player/service instance is replaced.
    private static final AtomicLong EPOCHS = new AtomicLong(1);
    private final ServerPlayer player;
    private Session session;
    private boolean applying;

    public WholeDepositServer(ServerPlayer player) {
        this.player = Objects.requireNonNull(player, "player");
    }

    public WholeDepositWire.Offer hello(WholeDepositWire.Hello hello) {
        Objects.requireNonNull(hello, "hello");
        if (!onServerThread() || applying || hello.containerId() != player.containerMenu.containerId) {
            return unsupported(hello);
        }
        try {
            Optional<WholeDepositView> view = WholeDepositView.open(player.containerMenu, player);
            if (view.isEmpty()) {
                close();
                return unsupported(hello);
            }
            Session current = session;
            if (current == null || current.ticket != hello.ticket()
                    || !current.view.sameStructure(view.get())) {
                long epoch = EPOCHS.getAndUpdate(value -> value == Long.MAX_VALUE ? value : value + 1);
                if (epoch == Long.MAX_VALUE) {
                    close();
                    return unsupported(hello);
                }
                current = new Session(view.get(), hello.ticket(), epoch);
                session = current;
            }
            // A renewed offer is an ordered barrier after the original transfer, not its prediction.
            current.view.menu().broadcastFullState();
            ensureCurrent(current, current.view);
            return new WholeDepositWire.Offer(hello.containerId(), hello.ticket(),
                    current.epoch, current.view.slots());
        } catch (RuntimeException failure) {
            close();
            LOGGER.log(System.Logger.Level.WARNING, "Cannot establish native whole-deposit session", failure);
            return unsupported(hello);
        }
    }

    public WholeDepositWire.Reply apply(WholeDepositWire.Request request) {
        Objects.requireNonNull(request, "request");
        if (!onServerThread()) {
            return reply(request, WholeDepositWire.Status.UNKNOWN, Optional.empty());
        }
        if (applying) {
            close();
            return reply(request, WholeDepositWire.Status.UNKNOWN, Optional.empty());
        }
        applying = true;
        try {
            return applyCurrent(request);
        } catch (RuntimeException failure) {
            close();
            LOGGER.log(System.Logger.Level.WARNING,
                    "Native whole-deposit attempt has no confirmed result (menu="
                    + request.containerId() + ", epoch=" + request.epoch()
                    + ", sequence=" + request.sequence() + ")", failure);
            return unknown(request);
        } finally {
            applying = false;
        }
    }

    private WholeDepositWire.Reply applyCurrent(WholeDepositWire.Request request) {
        Session current = session;
        if (current == null || current.epoch != request.epoch()
                || current.view.menu() != player.containerMenu
                || request.containerId() != player.containerMenu.containerId) {
            close();
            return reply(request, WholeDepositWire.Status.STALE_SESSION, Optional.empty());
        }
        Optional<WholeDepositView> opened = WholeDepositView.open(player.containerMenu, player);
        if (opened.isEmpty() || !current.view.sameStructure(opened.get())) {
            close();
            return reply(request, WholeDepositWire.Status.STALE_SESSION, Optional.empty());
        }
        WholeDepositView view = opened.get();
        if (request.sequence() < current.sequence) {
            return reject(request, WholeDepositWire.Status.DUPLICATE, view);
        }
        if (request.sequence() > current.sequence) {
            return reject(request, WholeDepositWire.Status.OUT_OF_ORDER, view);
        }
        if (current.sequence == Long.MAX_VALUE) {
            close();
            return reply(request, WholeDepositWire.Status.UNKNOWN, Optional.empty());
        }
        current.sequence++;
        Optional<Slot> source = view.source(request.sourceSlot());
        if (source.isEmpty()) {
            return reply(request, WholeDepositWire.Status.INVALID_PLAN, Optional.empty());
        }
        WholeDepositWire.Stock before = view.read(request.sourceSlot());
        if (!WholeDepositWire.same(before, request.before())) {
            return reject(request, WholeDepositWire.Status.STALE_STOCK, view);
        }
        if (before.source().isEmpty() || !before.carried().isEmpty() || !source.get().mayPickup(player)) {
            return reject(request, WholeDepositWire.Status.INVALID_PLAN, view);
        }
        Optional<List<ItemStack>> reconstructed = reconstruct(request, view, before);
        if (reconstructed.isEmpty()) {
            return reject(request, WholeDepositWire.Status.INVALID_PLAN, view);
        }
        List<ItemStack> target = reconstructed.get();
        WholeDepositWire.Stock expected = new WholeDepositWire.Stock(
                target, ItemStack.EMPTY, before.carried());
        List<ItemStack> original = before.cells();
        WholeDepositCommit.run(view.blockEntities(), () -> {
            int cell = 0;
            try {
                for (; cell < target.size(); cell++) {
                    if (!ItemStack.matches(original.get(cell), target.get(cell))) {
                        view.storage(cell).set(target.get(cell).copy());
                    }
                }
                source.get().set(ItemStack.EMPTY);
                if (!WholeDepositWire.same(expected, view.read(request.sourceSlot()))) {
                    throw new IllegalStateException("Native setters did not preserve the complete target");
                }
            } catch (RuntimeException failure) {
                // Restore only our writes while notifications are still deferred.
                // Once publication starts other observers can have changed the stock.
                if (cell == target.size()) {
                    restore(source.get(), before.source(), ItemStack.EMPTY, failure);
                    cell--;
                }
                for (; cell >= 0; cell--) {
                    restore(view.storage(cell), original.get(cell), target.get(cell), failure);
                }
                throw failure;
            }
        });
        ensureCurrent(current, view);
        if (!WholeDepositWire.same(expected, view.read(request.sourceSlot()))) {
            throw new IllegalStateException("Native notifications changed the complete target");
        }
        view.menu().broadcastChanges();
        ensureCurrent(current, view);
        WholeDepositWire.Stock after = view.read(request.sourceSlot());
        if (!WholeDepositWire.same(expected, after)) {
            throw new IllegalStateException("Native synchronization changed the complete target");
        }
        return reply(request, WholeDepositWire.Status.APPLIED, Optional.of(after));
    }

    private static void restore(Slot slot, ItemStack before, ItemStack written, RuntimeException failure) {
        try {
            if (!ItemStack.matches(before, written) && ItemStack.matches(slot.getItem(), written)) {
                slot.set(before.copy());
            }
        } catch (RuntimeException restoreFailure) {
            if (restoreFailure != failure) {
                failure.addSuppressed(restoreFailure);
            }
        }
    }

    private Optional<List<ItemStack>> reconstruct(WholeDepositWire.Request request,
            WholeDepositView view, WholeDepositWire.Stock before) {
        List<ItemStack> stock = before.cells();
        List<ItemStack> target = new ArrayList<>(stock.size());
        for (int cell = 0; cell < stock.size(); cell++) {
            WholeDepositWire.Target requested = request.target().get(cell);
            ItemStack after = requested.reference() < 0 ? ItemStack.EMPTY
                    : (requested.reference() == stock.size() ? before.source()
                    : stock.get(requested.reference())).copyWithCount(requested.count());
            ItemStack existing = stock.get(cell);
            if (((request.frozenMask() >>> cell) & 1L) != 0 && !ItemStack.matches(existing, after)) {
                return Optional.empty();
            }
            Slot slot = view.storage(cell);
            if (!ItemStack.matches(existing, after) && !existing.isEmpty() && !slot.mayPickup(player)) {
                return Optional.empty();
            }
            if (!after.isEmpty() && (!slot.mayPlace(after)
                    || after.getCount() > Math.min(after.getMaxStackSize(), slot.getMaxStackSize(after)))) {
                return Optional.empty();
            }
            target.add(after);
        }
        List<ItemStack> available = new ArrayList<>(stock);
        available.add(before.source());
        return cargo(available).equals(cargo(target)) ? Optional.of(List.copyOf(target)) : Optional.empty();
    }

    private static Map<StackKey, Long> cargo(List<ItemStack> stacks) {
        Map<StackKey, Long> totals = new HashMap<>();
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                totals.merge(GameStacks.keyOf(stack), (long) stack.getCount(), Long::sum);
            }
        }
        return totals;
    }

    private void ensureCurrent(Session current, WholeDepositView view) {
        Optional<WholeDepositView> live = WholeDepositView.open(player.containerMenu, player);
        if (current == null || session != current || view.menu() != player.containerMenu
                || live.isEmpty() || !view.sameStructure(live.get())) {
            throw new IllegalStateException("Native whole-deposit session changed during publication");
        }
    }

    private WholeDepositWire.Reply reject(WholeDepositWire.Request request,
            WholeDepositWire.Status status, WholeDepositView view) {
        if (view.source(request.sourceSlot()).isEmpty()) {
            return reply(request, status, Optional.empty());
        }
        Session current = session;
        view.menu().broadcastFullState();
        ensureCurrent(current, view);
        WholeDepositWire.Stock after = view.read(request.sourceSlot());
        return reply(request, status, Optional.of(after));
    }

    private WholeDepositWire.Reply unknown(WholeDepositWire.Request request) {
        try {
            Optional<WholeDepositView> view = WholeDepositView.open(player.containerMenu, player);
            if (view.isPresent() && request.containerId() == player.containerMenu.containerId
                    && view.get().source(request.sourceSlot()).isPresent()) {
                view.get().menu().broadcastFullState();
                return reply(request, WholeDepositWire.Status.UNKNOWN,
                        Optional.of(view.get().read(request.sourceSlot())));
            }
        } catch (RuntimeException synchronizationFailure) {
            LOGGER.log(System.Logger.Level.WARNING,
                    "Cannot synchronize the actual state of an unconfirmed whole-deposit attempt",
                    synchronizationFailure);
        }
        return reply(request, WholeDepositWire.Status.UNKNOWN, Optional.empty());
    }

    private boolean onServerThread() {
        MinecraftServer server = player.level().getServer();
        return server != null && server.isSameThread();
    }

    public void close() {
        if (!onServerThread()) {
            throw new IllegalStateException("Whole-deposit session closes on its server thread");
        }
        session = null;
    }

    private static WholeDepositWire.Offer unsupported(WholeDepositWire.Hello hello) {
        return new WholeDepositWire.Offer(hello.containerId(), hello.ticket(), 0, List.of());
    }

    private static WholeDepositWire.Reply reply(WholeDepositWire.Request request,
            WholeDepositWire.Status status, Optional<WholeDepositWire.Stock> after) {
        return new WholeDepositWire.Reply(request.containerId(), request.epoch(),
                request.sequence(), request.sourceSlot(), status, after);
    }

    private static final class Session {
        private final WholeDepositView view;
        private final long ticket;
        private final long epoch;
        private long sequence = 1;

        private Session(WholeDepositView view, long ticket, long epoch) {
            this.view = view;
            this.ticket = ticket;
            this.epoch = epoch;
        }
    }
}
