package io.github.eykettle.bentosort.deposit;

import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.ContainerContents;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.ItemStackSpec;
import io.github.eykettle.bentosort.plan.LayoutPlanner;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.Placement;
import io.github.eykettle.bentosort.plan.SlotTarget;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * The cells one deposit should fill, worked out before the click leaves the client.
 *
 * <p>A deposit is planned by laying the container out as if the stack were already in
 * it, and then reading back the cells that layout gives that stack. Planning it that
 * way rather than by looking for the first empty cell means a deposit lands where the
 * player's next sort would put it, so depositing and sorting agree instead of moving
 * the same stack twice.
 *
 * <p>Only cells the stack can actually enter are offered: a cell holding another item
 * is skipped, and so is one holding the same stack when it is already full. What is
 * left is the order to try, and the count that does not fit anywhere stays where the
 * player left it.
 */
public final class DepositPlanner {

    private DepositPlanner() {
    }

    /**
     * The cells to try, in order, or empty when the stack has nowhere to go.
     *
     * @param cells   the container's contents, one entry per cell
     * @param shape   the container's shape
     * @param settings the player's layout settings
     * @param stack   the stack being deposited
     * @param count   how many of it there are
     * @param maxStackSizeOf how many of a stack fit in one cell
     * @param frozen  the cells the deposit may not touch
     */
    public static Optional<List<Integer>> cellsFor(List<SlotTarget.SlotState> cells,
            ContainerShape shape, LayoutSettings settings, StackKey stack, int count,
            ToIntFunction<StackKey> maxStackSizeOf, FrozenCells frozen) {
        if (count < 1) {
            return Optional.empty();
        }
        List<SlotTarget.SlotState> future = new ArrayList<>(cells);
        future.add(new SlotTarget.SlotState(stack, count));
        List<ItemStackSpec> withTheStack = ContainerContents.of(future, frozen, maxStackSizeOf);

        LayoutPlanner planner = settings.plannerFor(shape).withFrozen(frozen);
        LayoutPlanner.Result planned = planner.arrange(withTheStack);
        if (!planned.placement().fits()) {
            return Optional.empty();
        }
        List<Integer> room = roomFor(SlotTarget.from(planned.placement(), cells, frozen), cells,
                stack, maxStackSizeOf, frozen);
        return room.isEmpty() ? Optional.empty() : Optional.of(List.copyOf(room));
    }

    /**
     * The cells the planned layout gives this stack that can still take some of it.
     *
     * <p>An empty cell can take a whole stack. A cell already holding this stack can
     * take the difference between what is there and what fits. Anything else is not
     * this stack's to fill.
     *
     * <p>A frozen cell is skipped before any of that is asked. Its target reads back
     * as what it holds now, so a frozen cell holding the same item as the deposit
     * would otherwise look like a cell the layout gave this stack — and a deposit
     * that filled it would be the move the guard exists to prevent.
     */
    private static List<Integer> roomFor(SlotTarget target, List<SlotTarget.SlotState> cells,
            StackKey stack, ToIntFunction<StackKey> maxStackSizeOf, FrozenCells frozen) {
        List<Integer> room = new ArrayList<>();
        int capacity = maxStackSizeOf.applyAsInt(stack);
        for (int cell = 0; cell < cells.size(); cell++) {
            if (frozen.contains(cell)) {
                continue;
            }
            SlotTarget.SlotState wanted = target.at(cell);
            if (!wanted.isOccupied() || !wanted.item().equals(stack)) {
                continue;
            }
            SlotTarget.SlotState held = cells.get(cell);
            if (held.isOccupied() && !held.item().equals(stack)) {
                continue;
            }
            if (held.count() < capacity) {
                room.add(cell);
            }
        }
        return room;
    }
}
