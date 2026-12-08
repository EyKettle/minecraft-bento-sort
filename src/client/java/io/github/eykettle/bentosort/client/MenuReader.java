package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class MenuReader {

    private MenuReader() {
    }

    static List<SlotTarget.SlotState> contents(SortableArea area, AbstractContainerMenu menu) {
        int cellCount = area.grid().shape().cellCount();
        List<SlotTarget.SlotState> cells = new ArrayList<>(cellCount);
        for (int cell = 0; cell < cellCount; cell++) {
            Slot slot = menu.getSlot(area.menuIndexOf(cell));
            cells.add(stateOf(slot.getItem()));
        }
        return cells;
    }

    static SlotTarget.SlotState stateOf(ItemStack stack) {
        return stack.isEmpty() ? SlotTarget.SlotState.EMPTY
                : new SlotTarget.SlotState(Stacks.keyOf(stack), stack.getCount());
    }
}
