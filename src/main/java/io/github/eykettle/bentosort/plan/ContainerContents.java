package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.StackKey;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * A container's cells read as the quantities the layout works in.
 *
 * <p>A container that holds 32 iron in one cell and 32 in another holds 64 iron,
 * and the layout is about where those 64 go, not about which cell held which
 * half. Reading the cells as quantities is what lets the layout merge a split
 * stack back into one cell when that is where it belongs.
 *
 * <p>The reading keeps the order the cells appear in, so two containers holding
 * the same things read the same way.
 */
public final class ContainerContents {

    private ContainerContents() {
    }

    /**
     * Totals every stack kind the cells hold.
     *
     * @param cells           what the container holds, in grid order
     * @param maxStackSizeOf  how many of a stack kind fit in one cell
     */
    public static List<ItemStackSpec> of(List<SlotTarget.SlotState> cells,
            ToIntFunction<StackKey> maxStackSizeOf) {
        Map<StackKey, Integer> totals = new LinkedHashMap<>();
        List<StackKey> order = new ArrayList<>();
        for (SlotTarget.SlotState cell : cells) {
            if (!cell.isOccupied()) {
                continue;
            }
            if (totals.containsKey(cell.item())) {
                totals.merge(cell.item(), cell.count(), Integer::sum);
            } else {
                totals.put(cell.item(), cell.count());
                order.add(cell.item());
            }
        }
        List<ItemStackSpec> specs = new ArrayList<>(order.size());
        for (StackKey key : order) {
            specs.add(new ItemStackSpec(key, totals.get(key), maxStackSizeOf.applyAsInt(key)));
        }
        return List.copyOf(specs);
    }

    /**
     * The contents of one run of cells, as quantities.
     *
     * <p>Used when a sort is confined to part of a container: the run reads as a
     * small container of its own, so a sort of it can be planned without letting
     * anything reach outside the run.
     */
    public static List<ItemStackSpec> ofRange(List<SlotTarget.SlotState> cells, List<Integer> cellIndices,
            ToIntFunction<StackKey> maxStackSizeOf) {
        List<SlotTarget.SlotState> picked = new ArrayList<>(cellIndices.size());
        for (int index : cellIndices) {
            picked.add(cells.get(index));
        }
        return of(picked, maxStackSizeOf);
    }
}
