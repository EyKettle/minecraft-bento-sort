package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.deposit.DepositPayload;
import io.github.eykettle.bentosort.deposit.DepositPlanner;
import io.github.eykettle.bentosort.deposit.DepositRoute;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Turns a shift-click into a deposit that lands where the layout says it belongs.
 *
 * <p>Only a container slot counts. A shift-click on the player's own inventory moves a
 * stack *out* of the container, which is a withdrawal, and a deposit is the other
 * direction; managing withdrawals would mean deciding what the player's inventory should
 * look like, which is theirs and not this mod's.
 *
 * <p>Which route the click takes is {@link DepositRoute}'s answer, and the fact it needs
 * — whether the other side has this mod — comes from the connection. That is why the
 * decision cannot be made once at start-up and is asked at each click instead: a player
 * who joins a server without the mod mid-session gets the route that works there.
 */
final class Deposits {

    private Deposits() {
    }

    /**
     * Whether this click was taken over, in which case the vanilla click must not run.
     *
     * <p>Returning true leaves the shift-click doing nothing at all, because the payload
     * carries the whole intention. Returning false lets the game handle it as it always
     * has.
     */
    /**
     * How many client ticks to let pass before sorting what a vanilla shift-click did.
     *
     * <p>One. The game predicts the click locally before it returns from the mouse event,
     * so the menu already shows the deposit by the next tick; waiting longer only makes
     * the stack sit in the wrong cell where the player can see it.
     */
    private static final int TICKS_BEFORE_SORT = 1;

    /** Ticks left before the sort that follows a vanilla shift-click, or zero for none. */
    private static int sortInTicks;

    static boolean intercept(AbstractContainerScreen<?> screen, int button,
            boolean shiftDown) {
        if (button != 0 || !shiftDown) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ModConfig.settings().managedDeposit()) {
            return false;
        }
        AbstractContainerMenu menu = screen.getMenu();
        Slot hovered = HoveredSlot.hoveredOf(screen);
        if (hovered == null || hovered.container == client.player.getInventory()) {
            return false;
        }
        DepositRoute route = DepositRoute.choose(true,
                ClientPlayNetworking.canSend(DepositPayload.TYPE));
        if (route == DepositRoute.CLIENT) {
            // The click goes through as vanilla, and the sort that follows puts the stack
            // where it belongs. A moment of wrong position is the price of working on a
            // server that cannot place it directly.
            sortInTicks = TICKS_BEFORE_SORT;
            return false;
        }
        if (route == DepositRoute.VANILLA) {
            return false;
        }
        return send(menu, hovered);
    }

    /**
     * Whether a sort is due for what a vanilla shift-click just did.
     *
     * <p>Asked once per client tick. Answering true clears the count, so a sort armed by
     * one click cannot fire twice.
     */
    static boolean sortDue() {
        if (sortInTicks == 0) {
            return false;
        }
        sortInTicks--;
        return sortInTicks == 0;
    }

    /**
     * Sends the deposit, or lets the click through when the layout has nothing to say.
     *
     * <p>Falling through to the vanilla click is deliberate: a container the player has
     * filled to the brim has no room for this stack, and a shift-click that does nothing
     * at all would leave them wondering whether the mod is working. The stack going
     * wherever vanilla puts it is still better than the stack going nowhere.
     */
    private static boolean send(AbstractContainerMenu menu, Slot source) {
        Optional<SortableArea> chosen = areaOf(menu);
        if (chosen.isEmpty()) {
            return false;
        }
        SortableArea area = chosen.get();
        List<SlotTarget.SlotState> cells = MenuReader.contents(area, menu);
        ItemStack stack = source.getItem();
        Optional<List<Integer>> cellsWanted = DepositPlanner.cellsFor(
                cells, area.grid().shape(), ModConfig.settings(), Stacks.keyOf(stack),
                stack.getCount(), key -> stack.getMaxStackSize());
        if (cellsWanted.isEmpty()) {
            return false;
        }
        List<Integer> menuSlots = cellsWanted.get().stream()
                .map(area::menuIndexOf)
                .toList();
        ClientPlayNetworking.send(new DepositPayload(menu.containerId, source.index, menuSlots));
        return true;
    }

    /** The area the whole container forms, which is what a deposit is planned against. */
    private static Optional<SortableArea> areaOf(AbstractContainerMenu menu) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return Optional.empty();
        }
        MenuReader.MenuView view = MenuReader.describe(menu, client.player);
        return SortableArea.of(view.slots(), -1, view.playerContainer());
    }
}
