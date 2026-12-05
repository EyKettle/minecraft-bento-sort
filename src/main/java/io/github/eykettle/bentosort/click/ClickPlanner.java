package io.github.eykettle.bentosort.click;

import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.SlotTarget;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * Turns a container's current contents into the clicks that reach a target.
 *
 * <p>A sort has no scratch space: the cursor holds one stack and every other
 * stack is somewhere the player is looking at. The walk therefore keeps the
 * cursor busy. With an empty cursor it picks up whatever is in the way: more of
 * an item the first unfilled cell is short of, or else the wrong stack standing
 * on a cell that should hold something else. With a full cursor it puts the
 * stack down wherever the target has room for it — merging into a pile of the
 * same item when one exists, because that is what turns two part stacks into
 * one full stack.
 *
 * <p>The plan is replayed before it is returned: the same click rules run over a
 * copy of the container, and a walk that does not land on the target is reported
 * as no plan rather than handed out. That is what makes the awkward cases safe —
 * a full container has no cell to park a stack in, and only a replay notices.
 */
public final class ClickPlanner {

    private final ToIntFunction<StackKey> maxStackSizeOf;

    /**
     * @param maxStackSizeOf how many items one cell of this container holds of
     *                       an item, which decides how much a click can merge
     */
    public ClickPlanner(ToIntFunction<StackKey> maxStackSizeOf) {
        this.maxStackSizeOf = maxStackSizeOf;
    }

    /**
     * The clicks that turn {@code current} into {@code target}, or nothing when
     * no walk over the cursor reaches it.
     *
     * <p>Nothing is returned when the two hold different items at all: a sort
     * rearranges what is there and never conjures or destroys a stack.
     */
    public List<Click> plan(CursorInventory current, SlotTarget target) {
        if (!sameCargo(current, target)) {
            return List.of();
        }
        CursorInventory walk = CursorInventory.holding(current.cells(), maxStackSizeOf);
        List<Click> clicks = new ArrayList<>();
        int guard = 4 * current.size() * current.size() + 32;
        while (!walk.matches(target)) {
            Click next = walk.carriedItem() == null
                    ? pickUp(walk, target)
                    : putDown(walk, target);
            if (next == null || guard-- <= 0) {
                return List.of();
            }
            walk.apply(next);
            clicks.add(next);
        }
        return List.copyOf(clicks);
    }

    /**
     * The click that takes something off the container while the cursor is empty.
     *
     * <p>The first cell that is not as the target wants it decides what to take.
     * A cell that is short of its item needs more of that item, so the stack to
     * take is one sitting where it is not wanted; a cell holding the wrong stack
     * hands that stack over, which starts the chain that finds it a home.
     */
    private Click pickUp(CursorInventory walk, SlotTarget target) {
        int firstWrong = firstWrongCell(walk, target);
        if (firstWrong < 0) {
            return null;
        }
        SlotTarget.SlotState want = target.at(firstWrong);
        SlotTarget.SlotState now = walk.at(firstWrong);
        if (!want.isOccupied()) {
            return Click.left(firstWrong);
        }
        if (now.isOccupied() && !now.item().equals(want.item())) {
            return Click.left(firstWrong);
        }
        int source = surplusSourceFor(walk, target, want.item(), firstWrong);
        return source < 0 ? null : Click.left(source);
    }

    /**
     * The click that puts the carried stack down.
     *
     * <p>Order of preference: a cell the target fills with exactly this many of
     * this item; a cell already holding this item that still wants more, where
     * the click merges; a cell the target wants this item in and that stands
     * empty; then any cell the target leaves empty, which is where a stack waits
     * while the rest of the container is put in order.
     */
    private Click putDown(CursorInventory walk, SlotTarget target) {
        StackKey carried = walk.carriedItem();
        int carriedCount = walk.carriedCount();
        int exact = -1;
        int merge = -1;
        int emptyTarget = -1;
        int swapTarget = -1;
        int parkingEmpty = -1;
        int parkingOccupied = -1;
        for (int cell = 0; cell < walk.size(); cell++) {
            SlotTarget.SlotState want = target.at(cell);
            SlotTarget.SlotState now = walk.at(cell);
            boolean heldSame = now.isOccupied() && now.item().equals(carried);
            if (want.isOccupied() && want.item().equals(carried)) {
                if (isRight(now, want)) {
                    continue;
                }
                if (!now.isOccupied() && want.count() == carriedCount && exact < 0) {
                    exact = cell;
                } else if (heldSame && merge < 0) {
                    merge = cell;
                } else if (!now.isOccupied() && emptyTarget < 0) {
                    emptyTarget = cell;
                } else if (!heldSame && now.isOccupied() && want.count() == carriedCount
                        && swapTarget < 0) {
                    swapTarget = cell;
                }
                continue;
            }
            if (!want.isOccupied()) {
                if (!now.isOccupied()) {
                    if (parkingEmpty < 0) {
                        parkingEmpty = cell;
                    }
                } else if (parkingOccupied < 0) {
                    parkingOccupied = cell;
                }
            }
        }
        if (exact >= 0) {
            return Click.left(exact);
        }
        if (merge >= 0) {
            return Click.left(merge);
        }
        if (emptyTarget >= 0) {
            return Click.left(emptyTarget);
        }
        if (swapTarget >= 0) {
            return Click.left(swapTarget);
        }
        if (parkingEmpty >= 0) {
            return Click.left(parkingEmpty);
        }
        if (parkingOccupied >= 0) {
            return Click.left(parkingOccupied);
        }
        return null;
    }

    /**
     * A cell holding this item with more of it than the target gives that cell,
     * which is where the shortfall elsewhere has to come from.
     */
    private static int surplusSourceFor(CursorInventory walk, SlotTarget target, StackKey item,
            int excluded) {
        int best = -1;
        int bestSurplus = 0;
        for (int cell = 0; cell < walk.size(); cell++) {
            if (cell == excluded || !item.equals(walk.itemAt(cell))) {
                continue;
            }
            SlotTarget.SlotState want = target.at(cell);
            int surplus = want.isOccupied() && want.item().equals(item)
                    ? walk.countAt(cell) - want.count()
                    : walk.countAt(cell);
            if (surplus > bestSurplus) {
                bestSurplus = surplus;
                best = cell;
            }
        }
        return best;
    }

    private static int firstWrongCell(CursorInventory walk, SlotTarget target) {
        for (int cell = 0; cell < walk.size(); cell++) {
            if (!isRight(walk.at(cell), target.at(cell))) {
                return cell;
            }
        }
        return -1;
    }

    private static boolean isRight(SlotTarget.SlotState now, SlotTarget.SlotState want) {
        if (now.isOccupied() != want.isOccupied()) {
            return false;
        }
        if (!now.isOccupied()) {
            return true;
        }
        return now.item().equals(want.item()) && now.count() == want.count();
    }

    /** Whether the container, with an empty cursor, already sits at the target. */
    public boolean isSettled(CursorInventory current, SlotTarget target) {
        return current.matches(target);
    }

    private static boolean sameCargo(CursorInventory current, SlotTarget target) {
        if (current.size() != target.cells().size()) {
            return false;
        }
        return totals(current).equals(totals(target));
    }

    private static Map<StackKey, Integer> totals(CursorInventory current) {
        Map<StackKey, Integer> totals = new LinkedHashMap<>();
        for (int cell = 0; cell < current.size(); cell++) {
            StackKey item = current.itemAt(cell);
            if (item != null) {
                totals.merge(item, current.countAt(cell), Integer::sum);
            }
        }
        return totals;
    }

    private static Map<StackKey, Integer> totals(SlotTarget target) {
        Map<StackKey, Integer> totals = new LinkedHashMap<>();
        for (SlotTarget.SlotState state : target.cells()) {
            if (state.isOccupied()) {
                totals.merge(state.item(), state.count(), Integer::sum);
            }
        }
        return totals;
    }
}
