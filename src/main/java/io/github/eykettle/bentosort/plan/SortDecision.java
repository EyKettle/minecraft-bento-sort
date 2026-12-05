package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.click.Click;
import io.github.eykettle.bentosort.click.ClickPlanner;
import io.github.eykettle.bentosort.click.CursorInventory;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.Region;
import io.github.eykettle.bentosort.layout.RegionLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * What pressing sort would do to a container, decided before anything is clicked.
 *
 * <p>A decision is one of four answers, and the caller has to tell them apart
 * before it touches the container: the container is already arranged, the
 * contents do not fit, a sort confined to one strip cannot place that strip, or
 * here are the clicks. Collapsing these into "clicks or nothing" would leave the
 * caller unable to say why nothing happened, and a player who gets no reaction
 * at all cannot tell a full box from a bug.
 */
public sealed interface SortDecision {

    /** The container already sits at the layout, so there is nothing to click. */
    record AlreadyArranged() implements SortDecision {
    }

    /**
     * The contents do not fit, no matter how tightly they are folded.
     *
     * @param needed    how many regions the contents ask for
     * @param available how many regions the container has
     */
    record DoesNotFit(int needed, int available) implements SortDecision {
    }

    /** The clicks that carry the container to its layout, in order. */
    record Clicks(List<Click> clicks) implements SortDecision {

        public Clicks {
            clicks = List.copyOf(clicks);
            if (clicks.isEmpty()) {
                throw new IllegalArgumentException("a click decision must carry at least one click");
            }
        }
    }

    /**
     * The layout exists but no order of clicks reaches it with one cursor.
     *
     * <p>Only a container with nowhere to park a stack gets here: every cell is
     * occupied and none holds the item that could be merged into. Moving a stack
     * needs an empty cell to set it down in, and this container has none.
     */
    record CannotRearrange() implements SortDecision {
    }

    /**
     * Decides what sorting the whole container does.
     *
     * @param cells          the container's contents in grid order
     * @param shape          the grid the container forms
     * @param settings       the player's layout configuration
     * @param maxStackSizeOf how many of a stack kind fit in one cell
     */
    static SortDecision wholeContainer(List<SlotTarget.SlotState> cells, ContainerShape shape,
            LayoutSettings settings, ToIntFunction<StackKey> maxStackSizeOf) {
        List<ItemStackSpec> contents = ContainerContents.of(cells, maxStackSizeOf);
        LayoutPlanner planner = settings.plannerFor(shape);
        LayoutPlanner.Result result = planner.arrange(contents);
        int available = settings.layoutOf(shape).regionCount();
        if (result.overflowed()) {
            return new DoesNotFit(result.placement().regionsNeeded(), available);
        }
        SlotTarget target = SlotTarget.from(result.placement());
        ClickPlanner clickPlanner = new ClickPlanner(maxStackSizeOf);
        CursorInventory current = CursorInventory.holding(cells, maxStackSizeOf);
        if (clickPlanner.isSettled(current, target)) {
            return new AlreadyArranged();
        }
        List<Click> clicks = clickPlanner.plan(current, target);
        if (clicks.isEmpty()) {
            return new CannotRearrange();
        }
        return new Clicks(clicks);
    }

    /**
     * Decides what sorting one strip does.
     *
     * <p>Only the strip's cells move. What was read out of N cells fits back into N
     * cells, so a strip is never reported as too small: the failure it can meet is
     * the one every rearrangement can, a container with nowhere to set a stack down.
     *
     * <p>The clicks the decision carries address cells of the strip, counting from
     * the strip's first cell; the caller maps them back to the container.
     *
     * @param cells          the container's contents in grid order
     * @param region         the strip being sorted
     * @param settings       the player's layout configuration
     * @param maxStackSizeOf how many of a stack kind fit in one cell
     */
    static SortDecision singleRegion(List<SlotTarget.SlotState> cells, Region region,
            LayoutSettings settings, ToIntFunction<StackKey> maxStackSizeOf) {
        List<ItemStackSpec> contents =
                ContainerContents.ofRange(cells, region.cellIndices(), maxStackSizeOf);
        LayoutPlanner planner = settings.plannerFor(new ContainerShape(region.cellCount(), 1));
        Optional<SlotTarget> target = planner.targetWithin(region.cellCount(), contents);
        if (target.isEmpty()) {
            // Reading N cells out and laying them back into N cells always fits, so
            // this is a guard rather than a state a player can reach.
            return new CannotRearrange();
        }
        List<SlotTarget.SlotState> stripCells = new ArrayList<>(region.cellCount());
        for (int cellIndex : region.cellIndices()) {
            stripCells.add(cells.get(cellIndex));
        }
        ClickPlanner clickPlanner = new ClickPlanner(maxStackSizeOf);
        CursorInventory current = CursorInventory.holding(stripCells, maxStackSizeOf);
        if (clickPlanner.isSettled(current, target.get())) {
            return new AlreadyArranged();
        }
        List<Click> clicks = clickPlanner.plan(current, target.get());
        if (clicks.isEmpty()) {
            return new CannotRearrange();
        }
        return new Clicks(clicks);
    }
}
