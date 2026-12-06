package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.click.Click;
import io.github.eykettle.bentosort.click.ClickButton;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.click.SettleDetector;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.OpenSortGate;
import io.github.eykettle.bentosort.plan.OpenSortGates;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.plan.SortMessages;
import io.github.eykettle.bentosort.plan.SortRequest;
import io.github.eykettle.bentosort.plan.SortRun;
import io.github.eykettle.bentosort.slots.MenuKind;
import io.github.eykettle.bentosort.slots.OpenedMenu;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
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

    private static SortableArea area;

    /** The gate for the open menu, keyed by which menu that is. */
    private static final OpenSortGates openGates = new OpenSortGates();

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

    /**
     * Holds the game's category pages, which a layout needs and the configuration
     * cannot read for itself.
     */
    private static final ItemGroupPages PAGES = new ItemGroupPages(ScreenHooks::world);

    static void install() {
        ModConfig.usePages(PAGES);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
                return;
            }
            Notice panelNotice = new Notice();
            notice = panelNotice;
            // One gate per screen. The gate remembers that it already sorted this
            // container, and a field shared across screens would carry that memory into
            // the next chest, which would then never be sorted at all.
            openGates.forget();
            reportStartUpProblems(panelNotice);
            ScreenEvents.afterForeground(screen).register(
                    (drawn, graphics, mouseX, mouseY, tickDelta) ->
                            draw(containerScreen, graphics, panelNotice));
            ScreenKeyboardEvents.afterKeyPress(screen).register(
                    (pressed, event) -> onKeyPressed(client, containerScreen, panelNotice, event));
            ScreenMouseEvents.allowMouseClick(screen).register(
                    (clicked, event) -> !Deposits.intercept(containerScreen, event));
            ScreenEvents.remove(screen).register(removed -> {
                notice = null;
                panelNotice.clear();
                openGates.forget();
                forget();
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(ScreenHooks::tick);
    }

    /**
     * What the category pages are built against, or null before a world is joined.
     *
     * <p>The pages are built from the registries of the world the player is in, and a
     * player who has not joined one has none. Answering null makes the page reader wait
     * rather than build against an empty registry and remember the emptiness.
     */
    private static ItemGroupPages.World world() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            return null;
        }
        return new ItemGroupPages.World(
                client.level.enabledFeatures(),
                // The same answer the creative screen uses to decide whether the
                // operator page is offered: building and the gamemaster permission
                // both, which is what makes a page's contents the ones this player
                // would actually see.
                client.player.canUseGameMasterBlocks(),
                client.level.registryAccess());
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
        // The pointer decides which container both presses mean: a chest screen holds
        // the player's inventory too, and pointing at it is how a player asks to sort
        // their own things. With the pointer over neither, the container wins.
        start(client, screen, press == BentoSortClient.Press.STRIP, hoveredMenuIndex(screen));
    }

    /**
     * Decides what the press asks for, and starts a run.
     *
     * <p>The area is found here, once, from the pointer position the caller read. A
     * run that looked it up again when it began would be answering a question this
     * method has already answered, and looking it up from a different position is a
     * way to sort a container the player did not point at.
     *
     * @param strip       whether the press asks for the strip under the pointer
     * @param hoveredMenu the menu slot under the pointer, or a negative number for none
     */
    private static void start(Minecraft client, AbstractContainerScreen<?> screen, boolean strip,
            int hoveredMenu) {
        if (notice == null) {
            return;
        }
        AbstractContainerMenu menu = screen.getMenu();
        OpenedMenu opened = MenuReader.read(menu, client.player);
        SortRequest.Aim aim = SortRequest.aim(opened, hoveredMenu,
                ModConfig.settings().sortUnknownMenus());
        Optional<SortableArea> chosen = SortRequest.areaOf(aim);
        if (chosen.isEmpty()) {
            Refusals.of(aim).ifPresent(notice::show);
            return;
        }
        SortableArea sortable = chosen.get();
        area = sortable;
        List<SlotTarget.SlotState> cells = MenuReader.contents(sortable, menu);
        int hoveredCell = HoveredSlot.cellOf(sortable.slots(), HoveredSlot.hoveredOf(screen));
        boolean cursorBusy = !menu.getCarried().isEmpty();

        SortRequest request = SortRequest.press(sortable, hoveredCell, !strip);
        SortRun.Start start = SortRun.press(request, cells, ModConfig.settings(),
                stack -> maxStackSizeOf(stack, menu, sortable), menu.containerId, cursorBusy,
                ModConfig.pace(), frozenCells(sortable, menu));
        if (start instanceof SortRun.Start.Stopped stopped) {
            if (request.announce()) {
                notice.show(stopped.message());
            }
            forget();
            return;
        }
        SortRun.Start.Started started = (SortRun.Start.Started) start;
        settle = new SettleDetector(SETTLE_TIMEOUT_TICKS);
        run = started.run();
        dispatch(client, screen, started.first());
        drain(client, screen);
    }

    /**
     * Starts the sort a request asks for, from an area the caller already found.
     *
     * <p>Used by the paths that were not started by a key press: a sort that follows a
     * deposit, and one that happens when a container opens. Both have already decided
     * which container they mean, and neither owes the player words when there is
     * nothing to do.
     */
    private static void start(Minecraft client, AbstractContainerScreen<?> screen,
            SortRequest request, SortableArea sortable) {
        if (notice == null) {
            return;
        }
        AbstractContainerMenu menu = screen.getMenu();
        area = sortable;
        List<SlotTarget.SlotState> cells = MenuReader.contents(sortable, menu);
        SortRun.Start start = SortRun.press(request, cells, ModConfig.settings(),
                stack -> maxStackSizeOf(stack, menu, sortable), menu.containerId,
                !menu.getCarried().isEmpty(), ModConfig.pace(), frozenCells(sortable, menu));
        if (start instanceof SortRun.Start.Stopped stopped) {
            if (request.announce()) {
                notice.show(stopped.message());
            }
            forget();
            return;
        }
        SortRun.Start.Started started = (SortRun.Start.Started) start;
        settle = new SettleDetector(SETTLE_TIMEOUT_TICKS);
        run = started.run();
        dispatch(client, screen, started.first());
        drain(client, screen);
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

    /** The cells of this area a sort may not touch, with the player's guard in force. */
    private static FrozenCells frozenCells(SortableArea area, AbstractContainerMenu menu) {
        return Bundles.cellsOf(area, menu, ModConfig.guardBundles());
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
            forget();
            return;
        }
        if (outcome instanceof SortRun.Outcome.Idle) {
            return;
        }
        if (outcome instanceof SortRun.Outcome.Notice shown) {
            notice.show(shown.message());
            forget();
        }
    }

    /** Forgets any run in progress, which is what every ending does. */
    private static void forget() {
        run = null;
        settle = null;
        area = null;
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
    /**
     * The menu slot the pointer is over, or a negative number when it is over none.
     *
     * <p>Read from the screen's own hovered slot rather than from the mouse position,
     * so a slot partly under the pointer counts the way the game counts it.
     */
    private static int hoveredMenuIndex(AbstractContainerScreen<?> screen) {
        Slot hovered = HoveredSlot.hoveredOf(screen);
        return hovered == null ? -1 : hovered.index;
    }

    private static void tick(Minecraft client) {
        OptionalScreens.openPending();
        sortAfterDeposit(client);
        sortOnOpen(client);
        if (run == null || settle == null) {
            return;
        }
        Screen current = client.gui.screen();
        if (!(current instanceof AbstractContainerScreen<?> screen)) {
            forget();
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
        OpenedMenu opened = MenuReader.read(screen.getMenu(), client.player);
        SortRequest.areaOf(SortRequest.aim(opened, -1, ModConfig.settings().sortUnknownMenus()))
                .ifPresent(sortable -> start(client, screen, SortRequest.afterTransfer(sortable),
                        sortable));
    }

    /**
     * Sorts a container once, shortly after it opens, when the player asked for that.
     *
     * <p>A chest screen opens before its contents do, so the gate waits for the menu
     * to stop changing rather than sorting the empty frame it started as. It also
     * fires once per screen: a player who opens a chest, takes something out and puts
     * it back has not asked for the chest to be rearranged again.
     *
     * <p>Only a container, never the screen that is the player's own inventory. Pressing
     * a key is a moment the player chose; opening a chest to look inside is not, and a
     * sort that ran on every inventory open would rearrange the one place the player
     * arranges by hand.
     */
    private static void sortOnOpen(Minecraft client) {
        if (run != null || !ModConfig.settings().sortOnOpen()) {
            return;
        }
        Screen current = client.gui.screen();
        if (!(current instanceof AbstractContainerScreen<?> screen)) {
            openGates.forget();
            return;
        }
        OpenedMenu opened = MenuReader.read(screen.getMenu(), client.player);
        if (opened.kind() == MenuKind.OWN_INVENTORY) {
            openGates.forget();
            return;
        }
        Optional<SortableArea> chosen =
                SortRequest.areaOf(SortRequest.aim(opened, -1,
                        ModConfig.settings().sortUnknownMenus()));
        if (chosen.isEmpty()) {
            openGates.forget();
            return;
        }
        // The gate belongs to this menu, not to the cursor. A player who picks a stack up
        // and puts it back is still looking at the same container they already had
        // sorted; forgetting that on every cursor move would sort the chest again after
        // every click they make, which is a rearrange they did not ask for on every
        // action they did.
        OpenSortGate.Step step = openGates.advance(
                screen.getMenu().containerId, fingerprint(screen.getMenu()), OPEN_SETTLE_TICKS);
        if (step == OpenSortGate.Step.SORT) {
            start(client, screen, SortRequest.onOpen(chosen.get()), chosen.get());
        }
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
