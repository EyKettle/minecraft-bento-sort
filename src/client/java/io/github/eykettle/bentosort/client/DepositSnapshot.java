package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.deposit.DepositPlanner;
import io.github.eykettle.bentosort.deposit.DepositService;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Reads the placement input and the expected region contents from the same menu view. */
record DepositSnapshot(DepositPlanner.Storage storage, List<Slot> slots,
        Map<Integer, ItemStack> stacks, StackKey incoming) {

    static DepositSnapshot read(AbstractContainerMenu menu, SortableArea area,
            LayoutSettings settings, ItemStack incoming, boolean guardBundles) {
        var shape = area.grid().shape();
        List<Slot> slots = new ArrayList<>(shape.cellCount());
        Map<Integer, ItemStack> stacks = new HashMap<>();
        List<SlotState> cells = new ArrayList<>(shape.cellCount());
        List<Integer> room = new ArrayList<>(shape.cellCount());
        Map<StackKey, Integer> limits = new HashMap<>();
        for (int cell = 0; cell < shape.cellCount(); cell++) {
            Slot slot = menu.getSlot(area.menuIndexOf(cell));
            ItemStack stack = slot.getItem().copy();
            slots.add(slot);
            stacks.put(slot.index, stack);
            SlotState state = MenuReader.stateOf(stack);
            cells.add(state);
            room.add(DepositService.roomIn(slot, incoming, stack));
            if (state.isOccupied()) {
                limits.putIfAbsent(state.item(), stack.getMaxStackSize());
            }
        }
        var frozen = Bundles.cellsOf(slots.size(), cell -> stacks.get(slots.get(cell).index),
                guardBundles);
        return new DepositSnapshot(new DepositPlanner.Storage(shape, settings, frozen, cells,
                limits, room), List.copyOf(slots), Map.copyOf(stacks), Stacks.keyOf(incoming));
    }

    Optional<DepositPlanner.Deposit> plan(int count) {
        return DepositPlanner.plan(storage, incoming, count);
    }

    List<Slot> targets(DepositPlanner.Deposit deposit) {
        return deposit.cells().stream().map(slots::get).toList();
    }

    Map<Integer, HashedStack> hashesAt(List<Slot> neighbors, HashedPatchMap.HashGenerator hash) {
        Map<Integer, HashedStack> expected = new HashMap<>();
        for (Slot slot : neighbors) {
            expected.put(slot.index, HashedStack.create(stacks.get(slot.index), hash));
        }
        return expected;
    }
}
