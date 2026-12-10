package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.click.Click;
import io.github.eykettle.bentosort.click.ClickPlanner;
import io.github.eykettle.bentosort.click.ClickRules;
import io.github.eykettle.bentosort.click.CursorInventory;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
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
     * @param frozen         the cells the sort may not touch
     */
    static SortDecision wholeContainer(List<SlotTarget.SlotState> cells, ContainerShape shape,
            LayoutSettings settings, ToIntFunction<StackKey> maxStackSizeOf,
            FrozenCells frozen) {
        return wholeContainer(cells, shape, settings, ClickRules.ordinary(maxStackSizeOf), frozen);
    }

    static SortDecision wholeContainer(List<SlotTarget.SlotState> cells, ContainerShape shape,
            LayoutSettings settings, ClickRules rules, FrozenCells frozen) {
        ToIntFunction<StackKey> maxStackSizeOf = rules.limits();
        List<ItemStackSpec> contents = ContainerContents.of(cells, frozen, maxStackSizeOf);
        LayoutPlanner planner = settings.plannerFor(shape).withFrozen(frozen);
        LayoutPlanner.Result result = planner.arrange(contents);
        int available = RegionLayout.of(shape, settings.widthPolicy(), frozen.indices())
                .regionCount();
        if (result.overflowed()) {
            // The guard takes a cell and the stack inside it out of the layout together,
            // so it never leaves a stack behind that has nowhere to go: an overflow here
            // means the contents the sort may move do not fit, whatever else is in the
            // box. Blaming the frozen cells would name a remedy that does not exist.
            return new DoesNotFit(result.placement().regionsNeeded(), available);
        }
        SlotTarget target = SlotTarget.from(result.placement(), cells, frozen);

        // The walk runs over the cells the sort may change and nothing else. Leaving
        // a frozen cell in it would be leaving a cell the walk could pour a stack
        // into, which is the one thing the guard exists to prevent; taking it out
        // makes that unreachable rather than merely checked for.
        List<Integer> free = freeCells(cells.size(), frozen);
        if (free.isEmpty()) {
            // Every cell is protected, so there is nothing a sort may move and nothing
            // it could be asked to move: the container is arranged as far as a sort
            // is concerned.
            return new AlreadyArranged();
        }
        List<SlotTarget.SlotState> freeNow = new ArrayList<>(free.size());
        List<SlotTarget.SlotState> freeTarget = new ArrayList<>(free.size());
        for (int cell : free) {
            freeNow.add(cells.get(cell));
            freeTarget.add(target.at(cell));
        }
        ClickPlanner clickPlanner = new ClickPlanner(maxStackSizeOf);
        CursorInventory current = CursorInventory.holding(freeNow, rules);
        SlotTarget narrowed = SlotTarget.of(1, freeTarget);
        if (clickPlanner.isSettled(current, narrowed)) {
            return new AlreadyArranged();
        }
        List<Click> clicks = clickPlanner.plan(current, narrowed);
        if (clicks.isEmpty()) {
            return new CannotRearrange();
        }
        return new Clicks(onContainerCells(clicks, free));
    }

    /** Every cell a sort may change, ascending. */
    private static List<Integer> freeCells(int cellCount, FrozenCells frozen) {
        List<Integer> free = new ArrayList<>(cellCount);
        for (int cell = 0; cell < cellCount; cell++) {
            if (!frozen.contains(cell)) {
                free.add(cell);
            }
        }
        return free;
    }

    /** Rewrites clicks over the free cells as clicks over the container's own cells. */
    private static List<Click> onContainerCells(List<Click> clicks, List<Integer> free) {
        List<Click> mapped = new ArrayList<>(clicks.size());
        for (Click click : clicks) {
            mapped.add(new Click(free.get(click.cell()), click.button()));
        }
        return mapped;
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
     * @param stripCells     the strip's cells in fill order, with any cell the sort may
     *                       not touch already left out
     * @param settings       the player's layout configuration
     * @param maxStackSizeOf how many of a stack kind fit in one cell
     */
    static SortDecision singleRegion(List<SlotTarget.SlotState> cells, List<Integer> stripCells,
            LayoutSettings settings, ToIntFunction<StackKey> maxStackSizeOf) {
        return singleRegion(cells, stripCells, settings, ClickRules.ordinary(maxStackSizeOf));
    }

    static SortDecision singleRegion(List<SlotTarget.SlotState> cells, List<Integer> stripCells,
            LayoutSettings settings, ClickRules rules) {
        ToIntFunction<StackKey> maxStackSizeOf = rules.limits();
        if (stripCells.isEmpty()) {
            return new CannotRearrange();
        }
        List<ItemStackSpec> contents =
                ContainerContents.ofRange(cells, stripCells, maxStackSizeOf);
        LayoutPlanner planner = settings.plannerFor(new ContainerShape(stripCells.size(), 1));
        Optional<SlotTarget> target = planner.targetWithin(stripCells.size(), contents);
        if (target.isEmpty()) {
            // Reading N cells out and laying them back into N cells always fits, so
            // this is a guard rather than a state a player can reach.
            return new CannotRearrange();
        }
        List<SlotTarget.SlotState> stripStates = new ArrayList<>(stripCells.size());
        for (int cellIndex : stripCells) {
            stripStates.add(cells.get(cellIndex));
        }
        ClickPlanner clickPlanner = new ClickPlanner(maxStackSizeOf);
        CursorInventory current = CursorInventory.holding(stripStates, rules);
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
