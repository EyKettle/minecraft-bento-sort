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
 * <p>Each stack kind keeps the position of its first appearance in the input.
 */
public final class ContainerContents {

    private ContainerContents() {
    }

    /**
     * Totals every stack kind the cells hold.
     *
     * @param cells           what the container holds, in encounter order
     * @param maxStackSizeOf  how many of a stack kind fit in one cell
     */
    public static List<ItemStackSpec> of(List<SlotTarget.SlotState> cells,
            ToIntFunction<StackKey> maxStackSizeOf) {
        return of(cells, FrozenCells.none(), maxStackSizeOf);
    }

    /**
     * Totals every stack kind the cells hold, leaving out cells a sort may not touch.
     *
     * <p>What a frozen cell holds is not part of what gets laid out: the layout may
     * not move it, so counting it would ask the layout to place a stack it has no
     * way to place.
     */
    public static List<ItemStackSpec> of(List<SlotTarget.SlotState> cells, FrozenCells frozen,
            ToIntFunction<StackKey> maxStackSizeOf) {
        Map<StackKey, Integer> totals = new LinkedHashMap<>();
        for (int cell = 0; cell < cells.size(); cell++) {
            if (frozen.contains(cell)) {
                continue;
            }
            SlotTarget.SlotState state = cells.get(cell);
            if (!state.isOccupied()) {
                continue;
            }
            totals.merge(state.item(), state.count(), Integer::sum);
        }
        List<ItemStackSpec> specs = new ArrayList<>(totals.size());
        totals.forEach((key, count) ->
                specs.add(new ItemStackSpec(key, count, maxStackSizeOf.applyAsInt(key))));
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
        return ofRange(cells, cellIndices, FrozenCells.none(), maxStackSizeOf);
    }

    /**
     * The contents of one run of cells, as quantities, leaving out frozen cells.
     *
     * <p>A strip is a run of cells, so a frozen cell inside one is left out of the
     * strip's own reading: the strip is then laid out over the cells it still has.
     */
    public static List<ItemStackSpec> ofRange(List<SlotTarget.SlotState> cells, List<Integer> cellIndices,
            FrozenCells frozen, ToIntFunction<StackKey> maxStackSizeOf) {
        List<SlotTarget.SlotState> picked = new ArrayList<>(cellIndices.size());
        for (int index : cellIndices) {
            if (frozen.contains(index)) {
                continue;
            }
            picked.add(cells.get(index));
        }
        return of(picked, maxStackSizeOf);
    }
}
