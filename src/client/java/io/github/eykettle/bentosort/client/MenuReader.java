package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class MenuReader {

    private MenuReader() {
    }

    record SortContents(List<SlotTarget.SlotState> cells, Map<StackKey, Integer> limits) {}

    /** Keep the first matching slot's limit in menu order, and the stacks in grid order. */
    static Optional<SortContents> contents(SortableArea area, AbstractContainerMenu menu) {
        var cells = new SlotTarget.SlotState[area.grid().shape().cellCount()];
        Map<StackKey, Integer> limits = new HashMap<>();
        for (OwnedSlot owned : area.slots()) {
            Slot slot = menu.getSlot(owned.menuIndex());
            ItemStack stack = slot.getItem();
            SlotTarget.SlotState state = stateOf(stack);
            cells[area.grid().cellIndexOf(owned.menuIndex())] = state;
            if (state.isOccupied()) {
                // Native clicks use the advertised limit. Planning a smaller pour
                // cannot prevent a backing container from truncating the actual one.
                int limit = slot.getMaxStackSize(stack);
                if (limit < state.count() || limit > slot.container.getMaxStackSize(stack)) {
                    return Optional.empty();
                }
                limits.putIfAbsent(state.item(), limit);
            }
        }
        return Optional.of(new SortContents(List.of(cells), Map.copyOf(limits)));
    }

    /** One observed menu value, including the cursor and retaining no live stacks. */
    record Contents(List<SlotTarget.SlotState> slots, SlotTarget.SlotState carried) {
        Contents {
            slots = List.copyOf(slots);
        }
    }

    static Contents snapshot(AbstractContainerMenu menu) {
        List<SlotTarget.SlotState> slots = new ArrayList<>(menu.slots.size());
        for (Slot slot : menu.slots) {
            slots.add(stateOf(slot.getItem()));
        }
        return new Contents(slots, stateOf(menu.getCarried()));
    }

    static SlotTarget.SlotState stateOf(ItemStack stack) {
        return stack.isEmpty() ? SlotTarget.SlotState.EMPTY
                : new SlotTarget.SlotState(Stacks.keyOf(stack), stack.getCount());
    }
}
