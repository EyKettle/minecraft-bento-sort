package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.click.ClickButton;
import io.github.eykettle.bentosort.click.ClickPacer;
import io.github.eykettle.bentosort.click.ClickRules;
import io.github.eykettle.bentosort.click.ClickStep;
import io.github.eykettle.bentosort.click.GameClicks;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.OpenSortGates;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.plan.SortMessages;
import io.github.eykettle.bentosort.plan.SortRequest;
import io.github.eykettle.bentosort.plan.SortRun;
import io.github.eykettle.bentosort.slots.MenuSlots;
import io.github.eykettle.bentosort.slots.OpenedMenu;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import io.github.eykettle.bentosort.stacks.GameStacks;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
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
 * one tick, a paced one sends at most once per client tick. Local prediction is
 * not an acknowledgement from the server.
 */
final class ScreenHooks {

    private ScreenHooks() {
    }

    /** The run under way, or null when no sort is happening. */
    private static SortRun run;

    private static final ClickPacer pacer = new ClickPacer();

    private static AbstractContainerScreen<?> runScreen;

    private static boolean manualRun;

    private static Notice notice;

    private static SortableArea area;

    /** The gate for the open menu, keyed by which menu that is. */
    private static final OpenSortGates<MenuReader.Contents> openGates = new OpenSortGates<>();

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
            reportStartUpProblems(panelNotice);
            ScreenEvents.afterForeground(screen).register(
                    (drawn, graphics, mouseX, mouseY, tickDelta) ->
                            draw(containerScreen, graphics, panelNotice));
            ScreenKeyboardEvents.afterKeyPress(screen).register(
                    (pressed, event) -> onKeyPressed(client, containerScreen, panelNotice, event));
            ScreenEvents.remove(screen).register(removed -> {
                Deposits.closed(containerScreen);
                notice = null;
                panelNotice.clear();
                openGates.forget();
                forget();
            });
        });
        ClientTickEvents.START_CLIENT_TICK.register(client -> pacer.beginTick());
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
        start(client, screen, press == BentoSortClient.Press.STRIP, hoveredMenuIndex(screen));
    }

    /**
     * Decides what the press asks for, and starts a run.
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
        OpenedMenu opened = MenuSlots.read(menu, client.player);
        boolean creativeScreen = screen instanceof CreativeModeInventoryScreen;
        boolean inventoryTab = creativeScreen
                && ((CreativeModeInventoryScreen) screen).isInventoryOpen();
        Optional<OpenedMenu> sortMenu =
                ScreenMenuTargets.manualSortMenu(opened, creativeScreen, inventoryTab);
        if (sortMenu.isEmpty()) {
            return;
        }
        SortRequest.Aim aim = SortRequest.aim(sortMenu.get(), hoveredMenu,
                ModConfig.settings().sortUnknownMenus());
        Optional<SortableArea> chosen = SortRequest.areaOf(aim);
        if (chosen.isEmpty()) {
            Refusals.of(aim).ifPresent(notice::show);
            return;
        }
        SortableArea sortable = chosen.get();
        area = sortable;
        List<SlotTarget.SlotState> cells = MenuReader.contents(sortable, menu);
        int hoveredCell = HoveredSlot.cellOf(sortable.grid(), HoveredSlot.hoveredOf(screen));
        boolean cursorBusy = !menu.getCarried().isEmpty();

        SortRequest request = SortRequest.press(sortable, hoveredCell, !strip);
        SortRun.Start start = SortRun.press(request, cells, ModConfig.settings(),
                new ClickRules(stack -> maxStackSizeOf(stack, menu, sortable), GameStacks::isBundle),
                menu.containerId, cursorBusy, ModConfig.pace(), frozenCells(sortable, menu));
        if (start instanceof SortRun.Start.Stopped stopped) {
            if (request.announce()) {
                notice.show(stopped.message());
            }
            forget();
            return;
        }
        SortRun.Start.Started started = (SortRun.Start.Started) start;
        run = started.run();
        runScreen = screen;
        manualRun = true;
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
                new ClickRules(stack -> maxStackSizeOf(stack, menu, sortable), GameStacks::isBundle),
                menu.containerId, !menu.getCarried().isEmpty(), ModConfig.pace(), frozenCells(sortable, menu));
        if (start instanceof SortRun.Start.Stopped stopped) {
            if (request.announce()) {
                notice.show(stopped.message());
            }
            forget();
            return;
        }
        SortRun.Start.Started started = (SortRun.Start.Started) start;
        run = started.run();
        runScreen = screen;
        manualRun = false;
        drain(client, screen);
    }

    /** Sends available clicks; the first click consumes the same tick limit. */
    private static void drain(Minecraft client, AbstractContainerScreen<?> screen) {
        while (run != null) {
            boolean live = screen == runScreen && client.gui.screen() == runScreen
                    && client.player != null && client.player.containerMenu == screen.getMenu();
            SortRun.Outcome outcome = run.step(
                    screen.getMenu().containerId, live, pacer.canSend(run.pace()));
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

    /** Sends one step's click, or finishes. */
    private static void dispatch(Minecraft client, AbstractContainerScreen<?> screen,
            SortRun.Outcome outcome) {
        if (outcome instanceof SortRun.Outcome.Send send) {
            sendClick(client, screen, send.step());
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
            showRunNotice(shown.message());
            forget();
        }
    }

    /** Forgets any run in progress, which is what every ending does. */
    private static void forget() {
        run = null;
        runScreen = null;
        manualRun = false;
        area = null;
    }

    /** Sends one slot click to the server. */
    private static void sendClick(Minecraft client, AbstractContainerScreen<?> screen,
            ClickStep step) {
        AbstractContainerMenu menu = screen.getMenu();
        Slot slot = menu.getSlot(area.menuIndexOf(step.click().cell()));
        if (!GameClicks.maySend(step, slot, menu.getCarried(), client.player)) {
            cancelRun();
            return;
        }
        int button = step.click().button() == ClickButton.LEFT ? 0 : 1;
        pacer.sent(run.pace());
        client.gameMode.handleContainerInput(
                menu.containerId, slot.index, button, ContainerInput.PICKUP, client.player);
        if (client.gui.screen() != screen || client.player == null
                || client.player.containerMenu != menu
                || !GameClicks.matchesAfter(step, slot, menu.getCarried())) {
            cancelRun();
        }
    }

    private static void cancelRun() {
        showRunNotice(new SortMessages.Message("bento-sort.notice.cancelled"));
        forget();
    }

    private static void showRunNotice(SortMessages.Message message) {
        if (manualRun && notice != null) {
            notice.show(message);
        }
    }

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
        if (run == null) {
            return;
        }
        Screen current = client.gui.screen();
        if (!(current instanceof AbstractContainerScreen<?> screen)) {
            forget();
            return;
        }
        drain(client, screen);
    }

    private static void sortAfterDeposit(Minecraft client) {
        if (run != null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        Deposits.readyAfterTransfer(client, screen)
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
        AbstractContainerMenu menu = screen.getMenu();
        if (client.player == null || client.player.containerMenu != menu) {
            openGates.forget();
            return;
        }
        openGates.observe(menu, () -> {
            OpenedMenu opened = MenuSlots.read(menu, client.player);
            return ScreenMenuTargets.openSortMenu(opened,
                    screen instanceof CreativeModeInventoryScreen)
                    .flatMap(target -> SortableArea.externalStorage(target,
                            ModConfig.settings().sortUnknownMenus()))
                    .map(sortable -> new OpenSortGates.Observation<>(MenuReader.snapshot(menu), sortable));
        }, OPEN_SETTLE_TICKS).ifPresent(sortable ->
                start(client, screen, SortRequest.onOpen(sortable), sortable));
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
