package io.github.eykettle.bentosort.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.deposit.DepositPayload;
import io.github.eykettle.bentosort.deposit.DepositPlanner;
import io.github.eykettle.bentosort.deposit.DepositRoute;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.slots.MenuKind;
import io.github.eykettle.bentosort.slots.OpenedMenu;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Turns a shift-click into a deposit that lands where the layout says it belongs.
 *
 * <p>A deposit takes a stack from the player's own inventory and puts it in the
 * container. The click whose source is the player's half of the menu is the one that does
 * that: the game pushes a container slot toward the player and a player slot toward the
 * container, so the direction is read off which half the pointer is in rather than
 * assumed.
 *
 * <p>The other direction is left to the game. A shift-click on a container slot moves a
 * stack towards the player, and vanilla fills the hotbar before the main grid; a mod that
 * placed it elsewhere would move stacks out of cells players have learned to expect them
 * in. Where the mod cannot improve on a habit, it keeps the habit.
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
     * How many client ticks to let pass before sorting what a vanilla shift-click did.
     *
     * <p>One. The game predicts the click locally before it returns from the mouse event,
     * so the menu already shows the deposit by the next tick; waiting longer only makes
     * the stack sit in the wrong cell where the player can see it.
     */
    private static final int TICKS_BEFORE_SORT = 1;

    /** Ticks left before the sort that follows a vanilla shift-click, or zero for none. */
    private static int sortInTicks;

    /**
     * Whether this click was taken over, in which case the vanilla click must not run.
     *
     * <p>The click is passed whole rather than as a button number. Two numbering schemes
     * reach this class and both are plain ints: a mouse button is numbered by the game's
     * input constants, a menu button by the container protocol, and they disagree. Taking
     * the event keeps each number with the declaration that gave it its meaning.
     *
     * <p>Returning true leaves the shift-click doing nothing at all, because the payload
     * carries the whole intention. Returning false lets the game handle it as it always
     * has.
     */
    static boolean intercept(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !event.hasShiftDown()) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null
                || ModConfig.settings().depositMode() == DepositMode.OFF) {
            return false;
        }
        Slot hovered = HoveredSlot.hoveredOf(screen);
        if (hovered == null) {
            return false;
        }
        // A deposit goes from the player's own inventory into the container, so the
        // stack being deposited is in the player's half of the menu and the slot the
        // pointer is over is the one it is leaving. The container the stack goes to is
        // then the one that is not the player's — never the slot under the pointer.
        if (hovered.container != client.player.getInventory()) {
            return false;
        }
        // The same gate the key press goes through. A crafting grid accepts any item and
        // forms a rectangle, so nothing about the slots themselves says it is off limits;
        // only the gate knows that, which is why every caller asks it. The pointer is
        // passed as absent on purpose: the container meant is the one that is not the
        // player's, and the pointer is over the player's own half by definition here.
        OpenedMenu opened = MenuReader.read(screen.getMenu(), client.player);
        if (opened.kind() == MenuKind.OWN_INVENTORY) {
            return false;
        }
        Optional<SortableArea> allowed = Refusals.area(opened, -1, ModConfig.settings());
        if (allowed.isEmpty()) {
            return false;
        }
        DepositRoute route = DepositRoute.choose(ModConfig.settings().depositMode(),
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
        return send(screen.getMenu(), allowed.get(), hovered);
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
    private static boolean send(AbstractContainerMenu menu, SortableArea area, Slot source) {
        List<SlotTarget.SlotState> cells = MenuReader.contents(area, menu);
        ItemStack stack = source.getItem();
        Optional<List<Integer>> cellsWanted = DepositPlanner.cellsFor(
                cells, area.grid().shape(), ModConfig.settings(), Stacks.keyOf(stack),
                stack.getCount(), key -> stack.getMaxStackSize(),
                Bundles.cellsOf(area, menu, ModConfig.guardBundles()));
        if (cellsWanted.isEmpty()) {
            return false;
        }
        List<Integer> menuSlots = cellsWanted.get().stream()
                .map(area::menuIndexOf)
                .toList();
        ClientPlayNetworking.send(new DepositPayload(menu.containerId, source.index, menuSlots));
        return true;
    }
}
