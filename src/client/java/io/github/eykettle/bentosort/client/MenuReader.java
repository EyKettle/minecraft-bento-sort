package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Reads an open menu as the layout core's values.
 *
 * <p>Everything the core needs is read here and nowhere else: which slots belong to
 * which container, what each holds, how much of it fits in one cell. The core never
 * touches a {@code Slot} or an {@code ItemStack}, which is what lets it be tested
 * without a running game.
 */
final class MenuReader {

    private MenuReader() {
    }

    /**
     * The slots of a menu, described for choosing a sortable area, and the number
     * the player's own inventory got among them.
     *
     * <p>Containers are numbered by first appearance in the menu rather than by any
     * property of the container itself, so two distinct containers can never share
     * a number and the same container always gets the same one.
     */
    static MenuView describe(AbstractContainerMenu menu, Player player) {
        Inventory inventory = player.getInventory();
        Map<Object, Integer> numbers = new IdentityHashMap<>();
        List<OwnedSlot> slots = new ArrayList<>(menu.slots.size());
        int playerContainer = -1;
        for (Slot slot : menu.slots) {
            Integer known = numbers.get(slot.container);
            if (known == null) {
                known = numbers.size();
                numbers.put(slot.container, known);
            }
            if (slot.container == inventory && playerContainer < 0) {
                playerContainer = known;
            }
            slots.add(new OwnedSlot(
                    slot.index,
                    slot.x,
                    slot.y,
                    known,
                    slot.mayPlace(ItemStack.EMPTY),
                    isHotbar(slot, inventory)));
        }
        return new MenuView(slots, playerContainer);
    }

    /** What each cell of the area holds, in grid order. */
    static List<SlotTarget.SlotState> contents(SortableArea area, AbstractContainerMenu menu) {
        int cellCount = area.grid().shape().cellCount();
        List<SlotTarget.SlotState> cells = new ArrayList<>(cellCount);
        for (int cell = 0; cell < cellCount; cell++) {
            Slot slot = menu.slots.get(area.menuIndexOf(cell));
            ItemStack stack = slot.getItem();
            cells.add(stack.isEmpty()
                    ? SlotTarget.SlotState.EMPTY
                    : new SlotTarget.SlotState(Stacks.keyOf(stack), stack.getCount()));
        }
        return cells;
    }

    /** The menu slot under the pointer, if the screen reports one. */
    static Optional<Slot> hovered(AbstractContainerMenu menu, int hoveredIndex) {
        if (hoveredIndex < 0 || hoveredIndex >= menu.slots.size()) {
            return Optional.empty();
        }
        return Optional.of(menu.slots.get(hoveredIndex));
    }

    /**
     * What one read of a menu yields once the game's types are left behind.
     *
     * @param slots           every menu slot, described
     * @param playerContainer the number the player's inventory got, or a negative
     *                        number when the menu has no player inventory at all
     */
    record MenuView(List<OwnedSlot> slots, int playerContainer) {

        MenuView {
            slots = List.copyOf(slots);
        }
    }

    private static boolean isHotbar(Slot slot, Inventory inventory) {
        if (slot.container != inventory) {
            return false;
        }
        int index = slot.getContainerSlot();
        return index >= 0 && index < Inventory.SELECTION_SIZE;
    }
}
