package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.click.Click;
import io.github.eykettle.bentosort.click.ClickButton;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.click.SettleDetector;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.OpenSortGate;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.plan.SortMessages;
import io.github.eykettle.bentosort.plan.SortRun;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Connects the keys, the screen and the plan.
 *
 * <p>Everything that runs while a container is open is hung on the screen rather
 * than on a global key binding. The game sends key presses to the open screen first
 * and only feeds {@code KeyMapping} when no screen is up, so a binding's
 * {@code consumeClick} never fires while the player is looking at a chest — which is
 * the only time this mod does anything. The screen's own key events are the one place
 * that sees the press.
 *
 * <p>A run lives for one container. It is dropped when the screen closes or the menu
 * changes, since its remaining clicks were computed from contents that no longer
 * exist. How fast the clicks go out is the player's choice: an instant plan leaves in
 * one tick, a paced one waits for each click's result so the server judges every click
 * against the one before it.
 */
final class ScreenHooks {

    private ScreenHooks() {
    }

    /** The run under way, or null when no sort is happening. */
    private static SortRun run;

    private static SettleDetector settle;

    private static Notice notice;

    private static int containerId = -1;

    private static SortableArea area;

    /** The gate that decides when a freshly opened container has arrived. */
    private static OpenSortGate openGate;

    /**
     * Reads the player's configuration once, at client start.
     *
     * <p>Reading it per sort would put a disk read inside a key press; a player who
     * edits the file by hand while the game is running gets the loaded copy until
     * they run {@code /bentosort reload}, which says there and then what it could not
     * read rather than holding the complaint until a container is opened.
     */
    static void loadConfig() {
        List<String> problems = ModConfig.load();
        if (!problems.isEmpty()) {
            startUpProblems = problems;
        }
    }

    /** What was wrong with the configuration file, said on the first container opened. */
    private static List<String> startUpProblems = List.of();

    static void install() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
                return;
            }
            Notice panelNotice = new Notice();
            notice = panelNotice;
            reportStartUpProblems(panelNotice);
            ScreenEvents.afterForeground(screen).register(
                    (drawn, graphics, mouseX, mouseY, tickDelta) ->
                            draw(containerScreen, graphics, panelNotice));
            ScreenKeyboardEvents.afterKeyPress(screen).register(
                    (pressed, event) -> onKeyPressed(client, containerScreen, panelNotice, event));
            ScreenMouseEvents.allowMouseClick(screen).register(
                    (clicked, event) -> !Deposits.intercept(containerScreen, event.button(),
                            event.hasShiftDown()));
            ScreenEvents.remove(screen).register(removed -> {
                notice = null;
                panelNotice.clear();
                run = null;
                settle = null;
                area = null;
                containerId = -1;
                openGate = null;
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(ScreenHooks::tick);
    }

    /**
     * Says once what the configuration file cost.
     *
     * <p>A player who mistyped their families would otherwise sort a chest and see
     * the arrangement they did not write, with nothing to say why. One container is
     * enough: the mod is not going to interrupt every chest with the same sentence.
     */
    private static void reportStartUpProblems(Notice panelNotice) {
        if (startUpProblems.isEmpty()) {
            return;
        }
        List<String> reported = startUpProblems;
        startUpProblems = List.of();
        panelNotice.show(new SortMessages.Message(
                "bento-sort.notice.config-problem", reported.getFirst()));
    }

    private static void draw(AbstractContainerScreen<?> screen,
            GuiGraphicsExtractor graphics, Notice panelNotice) {
        panelNotice.draw(graphics, Minecraft.getInstance().font,
                screen.leftPos, screen.topPos, screen.imageWidth);
    }

    /**
     * Handles a key press while a container is open.
     *
     * <p>A sort already under way swallows its keys: two runs clicking into one
     * container would each undo the other's work.
     */
    private static void onKeyPressed(Minecraft client, AbstractContainerScreen<?> screen,
            Notice panelNotice, KeyEvent event) {
        if (run != null) {
            return;
        }
        boolean allMatches = BentoSortClient.sortAll != null
                && BentoSortClient.sortAll.matches(event);
        boolean stripMatches = BentoSortClient.sortStrip != null
                && BentoSortClient.sortStrip.matches(event);
        BentoSortClient.Press press =
                BentoSortClient.pressOf(event.hasControlDown(), allMatches, stripMatches);
        if (press == BentoSortClient.Press.NONE) {
            return;
        }
        notice = panelNotice;
        start(client, screen, press == BentoSortClient.Press.STRIP);
    }

    /** Decides what the press asks for and either shows a notice or starts a run. */
    private static void start(Minecraft client, AbstractContainerScreen<?> screen, boolean strip) {
        start(client, screen, strip, true);
    }

    /**
     * Decides what the press asks for, and starts a run.
     *
     * @param announce whether words are owed when nothing can be done. A key press is a
     *                 request and deserves an answer; a sort that follows a deposit is a
     *                 consequence of one, and the player did not ask for it separately.
     */
    private static void start(Minecraft client, AbstractContainerScreen<?> screen, boolean strip,
            boolean announce) {
        if (notice == null) {
            return;
        }
        AbstractContainerMenu menu = screen.getMenu();
        MenuKinds.Reach reach = MenuKinds.reach(screen, hoveredIndex(screen));
        if (!(reach instanceof MenuKinds.Reach.Area chosen)) {
            if (announce) {
                notice.show(refusal(reach));
            }
            return;
        }
        area = chosen.area();
        containerId = menu.containerId;
        List<SlotTarget.SlotState> cells = MenuReader.contents(area, menu);
        int hoveredCell = HoveredSlot.cellOf(area.slots(), HoveredSlot.hoveredOf(screen));
        boolean cursorBusy = !menu.getCarried().isEmpty();

        SortRun.Start start = SortRun.press(cells, area, hoveredCell, !strip,
                ModConfig.settings(),
                stack -> maxStackSizeOf(stack, menu, area), containerId, cursorBusy,
                ModConfig.pace());
        if (start instanceof SortRun.Start.Stopped stopped) {
            if (announce) {
                notice.show(stopped.message());
            }
            area = null;
            containerId = -1;
            return;
        }
        SortRun.Start.Started started = (SortRun.Start.Started) start;
        settle = new SettleDetector(SETTLE_TIMEOUT_TICKS);
        run = started.run();
        dispatch(client, screen, started.first());
        drain(client, screen);
    }

    /**
     * The words that go with a screen this mod will not touch.
     *
     * <p>A container whose slots do not line up gets its own sentence, because the
     * player may still expect that one to sort and needs to know why it did not. The
     * other two are the screens this mod never acts on, and one sentence covers both.
     */
    private static SortMessages.Message refusal(MenuKinds.Reach reach) {
        if (reach instanceof MenuKinds.Reach.NoGrid) {
            return new SortMessages.Message("bento-sort.notice.no-grid");
        }
        return new SortMessages.Message("bento-sort.notice.not-storage");
    }

    /**
     * Sends whatever the run can send right now, without waiting for a tick.
     *
     * <p>An instant plan is a whole container's worth of clicks, and sending one per
     * tick would make a sort that could be over in a frame take two seconds. This
     * keeps asking until the run has nothing to hand over, so the wait is measured in
     * clicks rather than in ticks. A paced run answers {@link SortRun.Outcome.Idle}
     * on its second question and stops here.
     */
    private static void drain(Minecraft client, AbstractContainerScreen<?> screen) {
        while (run != null) {
            SortRun.Outcome outcome = run.step(
                    screen.getMenu().containerId, true, isSettled(screen));
            if (outcome instanceof SortRun.Outcome.Idle) {
                return;
            }
            dispatch(client, screen, outcome);
        }
    }

    /**
     * Whether the container has caught up with the last click sent.
     *
     * <p>An instant run never asks: it does not hold a click back, so there is
     * nothing to wait for and no fingerprint worth building. Answering here without
     * reading the menu keeps the whole plan inside one tick instead of hashing
     * thirty-six slots between every click.
     */
    private static boolean isSettled(AbstractContainerScreen<?> screen) {
        if (run != null && run.pace() == ClickPace.INSTANT) {
            return true;
        }
        if (settle == null) {
            return true;
        }
        return settle.isSettled(fingerprint(screen.getMenu()));
    }

    /** Sends one step's click, or finishes. */
    private static void dispatch(Minecraft client, AbstractContainerScreen<?> screen,
            SortRun.Outcome outcome) {
        if (outcome instanceof SortRun.Outcome.Send send) {
            sendClick(client, screen, send.click());
            return;
        }
        if (outcome instanceof SortRun.Outcome.Finished) {
            run = null;
            settle = null;
            area = null;
            containerId = -1;
            return;
        }
        if (outcome instanceof SortRun.Outcome.Idle) {
            return;
        }
        if (outcome instanceof SortRun.Outcome.Notice shown) {
            notice.show(shown.message());
            run = null;
            settle = null;
            area = null;
            containerId = -1;
        }
    }

    /** Sends one slot click to the server. */
    private static void sendClick(Minecraft client, AbstractContainerScreen<?> screen, Click click) {
        int slotId = area.menuIndexOf(click.cell());
        int button = click.button() == ClickButton.LEFT ? 0 : 1;
        if (settle != null && run != null && run.pace() == ClickPace.PACED) {
            settle.markSent(fingerprint(screen.getMenu()));
        }
        client.gameMode.handleContainerInput(
                screen.getMenu().containerId, slotId, button, ContainerInput.PICKUP, client.player);
    }

    /**
     * Advances a running sort once per tick.
     *
     * <p>An instant run sends its whole plan inside the press, so it has already
     * finished by the time a tick comes round; one that is still here is paced, and
     * a paced run is the only kind that waits for a settlement.
     */
    private static void tick(Minecraft client) {
        OptionalScreens.openPending();
        sortAfterDeposit(client);
        sortOnOpen(client);
        if (run == null || settle == null) {
            return;
        }
        Screen current = client.gui.screen();
        if (!(current instanceof AbstractContainerScreen<?> screen)) {
            run = null;
            settle = null;
            area = null;
            containerId = -1;
            return;
        }
        settle.tick();
        drain(client, screen);
    }

    /**
     * Sorts the container a vanilla shift-click just put a stack into.
     *
     * <p>This is the route a server without the mod gets. The click goes through as the
     * game would have it, and the sort that follows gathers the stack into its region, so
     * the player sees the deposit arrive in the wrong cell for a tick and then move. It is
     * not silent when it cannot act: the sort itself reports what it found, because a
     * player who turned managed deposit on expects a deposit, not a diagnosis of why one
     * did not happen.
     */
    private static void sortAfterDeposit(Minecraft client) {
        if (!Deposits.sortDue()) {
            return;
        }
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        start(client, screen, false, false);
    }

    /**
     * Sorts a container once, shortly after it opens, when the player asked for that.
     *
     * <p>A chest screen opens before its contents do, so the gate waits for the menu
     * to stop changing rather than sorting the empty frame it started as. It also
     * fires once per screen: a player who opens a chest, takes something out and puts
     * it back has not asked for the chest to be rearranged again.
     *
     * <p>Only containers, never the player's own inventory screen. Pressing a key is
     * a moment the player chose; opening a chest to look inside is not, and a sort
     * that runs on every inventory open would rearrange the one place the player
     * arranges by hand.
     */
    private static void sortOnOpen(Minecraft client) {
        if (run != null || !ModConfig.settings().sortOnOpen()) {
            return;
        }
        Screen current = client.gui.screen();
        if (!(current instanceof AbstractContainerScreen<?> screen)
                || !(MenuKinds.reach(screen, -1) instanceof MenuKinds.Reach.Area)
                || !screen.getMenu().getCarried().isEmpty()) {
            openGate = null;
            return;
        }
        if (openGate == null) {
            openGate = new OpenSortGate();
        }
        OpenSortGate.Step step = openGate.advance(
                fingerprint(screen.getMenu()), OPEN_SETTLE_TICKS);
        if (step == OpenSortGate.Step.SORT) {
            start(client, screen, false);
        }
    }

    /** The index of the menu slot under the pointer, or a negative number for none. */
    private static int hoveredIndex(AbstractContainerScreen<?> screen) {
        Slot hovered = HoveredSlot.hoveredOf(screen);
        return hovered == null ? -1 : hovered.index;
    }

    /**
     * What the container looks like now, as text.
     *
     * <p>The stack on the cursor is part of it: a click that only picks something up
     * changes no slot, and a fingerprint that watched slots alone would call that
     * click never landing.
     */
    private static String fingerprint(AbstractContainerMenu menu) {
        StringBuilder text = new StringBuilder(menu.slots.size() * 8);
        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            text.append(stack.isEmpty() ? "-" : Stacks.keyOf(stack).toString())
                    .append(':')
                    .append(stack.getCount())
                    .append('|');
        }
        ItemStack carried = menu.getCarried();
        text.append(carried.isEmpty() ? "-" : Stacks.keyOf(carried).toString())
                .append(':')
                .append(carried.getCount());
        return text.toString();
    }

    /** How many of this stack kind fit in one cell of this container. */
    private static int maxStackSizeOf(StackKey stack, AbstractContainerMenu menu,
            SortableArea area) {
        for (OwnedSlot owned : area.slots()) {
            Slot slot = menu.slots.get(owned.menuIndex());
            if (!slot.getItem().isEmpty() && Stacks.keyOf(slot.getItem()).equals(stack)) {
                return slot.getMaxStackSize(slot.getItem());
            }
        }
        return DEFAULT_STACK_SIZE;
    }

    /**
     * How many ticks to wait for a click's result before moving on.
     *
     * <p>Long enough for a slow connection to answer, short enough that a click which
     * changes nothing does not stall the sort.
     */
    private static final int SETTLE_TIMEOUT_TICKS = 20;

    /** The stack size assumed for an item the container has never held. */
    private static final int DEFAULT_STACK_SIZE = 64;
    /**
     * How many reads in a row must agree before an opening container counts as arrived.
     *
     * <p>A chest's contents arrive one packet after the screen does, and a shulker box
     * in a laggy world can take a tick more; two agreeing reads covers both without
     * making the player wait long enough to notice.
     */
    private static final int OPEN_SETTLE_TICKS = 2;

}
