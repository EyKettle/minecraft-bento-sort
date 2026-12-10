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
 * stack is somewhere the player is looking at. The walk works in two passes, each
 * with a reason to be correct.
 *
 * <p>The first pass packs each item into full stacks plus at most one partial
 * stack — the shape a layout computes from the same total. That is what makes the
 * second pass possible: once both sides hold the same stacks, a cell either holds
 * what the target wants there or holds a stack that belongs in another wrong cell,
 * so every difference is one of two kinds and each has a move of its own.
 *
 * <p>The second pass is stated at {@link #moveStacksIntoPlace}: a partial stack and
 * a full stack of one item are exchanged in place, and stacks of different items
 * are carried around the cycle of cells that want them.
 *
 * <p>Neither pass needs a cell to spare. Pouring one cell of an item into another
 * puts the remainder straight back where it came from; and lifting a stack out of
 * a cell leaves a hole that the cycle of stacks closes by itself.
 *
 * <p>Occupied exchanges use the model's captured click behavior. Whole pickup and
 * placement into empty cells remain primary actions; a bundle exchange can use
 * the secondary action without treating it as a counted split.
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
     * <p>Nothing is returned when the two hold different items altogether: a sort
     * rearranges what is there and never conjures or destroys a stack. The walk is
     * checked against the target at the end rather than assumed to land on it,
     * because a walk worth handing out is one that was seen to arrive.
     */
    public List<Click> plan(CursorInventory current, SlotTarget target) {
        if (!sameCargo(current, target)) {
            return List.of();
        }
        CursorInventory walk = current.copy();
        if (walk.matches(target)) {
            return List.of();
        }
        List<Click> clicks = new ArrayList<>();
        try {
            packIntoStacks(walk, clicks);
            moveStacksIntoPlace(walk, target, clicks);
        } catch (UnsupportedOperationException unsafeGesture) {
            return List.of();
        }
        return walk.matches(target) && walk.carriedItem() == null
                ? List.copyOf(clicks) : List.of();
    }

    /** Whether the container, with an empty cursor, already sits at the target. */
    public boolean isSettled(CursorInventory current, SlotTarget target) {
        return current.matches(target);
    }

    /**
     * Packs every item into full stacks plus at most one partial stack.
     *
     * <p>The item's cells are taken in order and each is filled before the next is
     * looked at, pouring only from cells that come after it. Everything already
     * filled is therefore never touched again, and the item's total stays where it
     * was. The cell being filled takes as much as the item still needs and can
     * hold; once the remaining total is smaller than a stack the last cell takes
     * all of it, so the leftover collects into one stack instead of scattering.
     */
    private void packIntoStacks(CursorInventory walk, List<Click> clicks) {
        for (StackKey item : distinctItems(walk)) {
            int max = maxStackSizeOf.applyAsInt(item);
            List<Integer> cells = cellsOf(walk, item);
            int remaining = 0;
            for (int cell : cells) {
                remaining += walk.countAt(cell);
            }
            for (int index = 0; index < cells.size() && remaining > 0; index++) {
                int destination = cells.get(index);
                int goal = Math.min(max, remaining);
                fill(walk, clicks, item, cells, index, goal);
                remaining -= goal;
            }
        }
    }

    /**
     * Fills the cell at {@code from} up to {@code goal} by pouring the item's later
     * cells into it, leaving everything before {@code from} alone.
     */
    private static void fill(CursorInventory walk, List<Click> clicks, StackKey item,
            List<Integer> cells, int from, int goal) {
        int destination = cells.get(from);
        while (walk.countAt(destination) < goal) {
            int source = -1;
            for (int index = from + 1; index < cells.size(); index++) {
                int cell = cells.get(index);
                if (item.equals(walk.itemAt(cell)) && walk.countAt(cell) > 0) {
                    source = cell;
                    break;
                }
            }
            if (source < 0) {
                return;
            }
            pour(walk, clicks, source, destination);
        }
    }

    /**
     * Pours one cell's stack into another, putting back whatever did not fit.
     *
     * <p>The source is emptied by the pickup, so the remainder has a home that is
     * not a scratch slot: it goes back into the cell it came from.
     */
    private static void pour(CursorInventory walk, List<Click> clicks, int source,
            int destination) {
        click(walk, clicks, Click.left(source));
        click(walk, clicks, Click.left(destination));
        if (walk.carriedItem() != null) {
            click(walk, clicks, Click.left(source));
        }
    }

    /**
     * Moves every stack to the cell the target wants it in.
     *
     * <p>Packing left each item as full stacks plus at most one partial stack,
     * which is the shape the target holds too, so the two sides agree cell by cell
     * on how many stacks of an item exist and differ only over which cell holds
     * which. Two cases cover every difference, and each has a move that needs no
     * cell to spare.
     *
     * <p><b>A partial stack and a full stack of the same item, in each other's
     * cells.</b> Laying a partial stack on a full one moves nothing, so the walk
     * lifts the fuller cell instead, merges it into the partial one until that cell
     * is full and right, and drops the remainder into the cell it just emptied —
     * which is exactly what that cell wanted. Three clicks, no hole needed.
     *
     * <p><b>Stacks of different items out of place.</b> The walk lifts a wrong
     * cell, carries its stack to the cell that wants it, and takes that cell's
     * stack in exchange. The chain follows the stacks around a cycle and ends when
     * it reaches the cell the walk emptied first, which is where the last stack
     * belongs. Swapping only ever moves stacks of different items, so no merge can
     * swallow one on the way.
     *
     * <p>Both cases turn at least one cell right and never touch a cell that is
     * already right, so the number of right cells only rises, and the walk ends on
     * the target rather than near it.
     */
    private void moveStacksIntoPlace(CursorInventory walk, SlotTarget target, List<Click> clicks) {
        int guard = 16 * walk.size() * walk.size() + 64;
        while (guard-- > 0) {
            int sameItem = firstSameItemSwap(walk, target);
            if (sameItem >= 0) {
                swapSameItem(walk, target, clicks, sameItem);
                continue;
            }
            int wrong = firstWrongCell(walk, target);
            if (wrong < 0) {
                return;
            }
            followCycle(walk, target, clicks, wrong);
        }
    }

    /**
     * The first wrong cell whose stack belongs in a wrong cell of the same item,
     * which is a partial stack and a full stack of one item in each other's cells.
     */
    private static int firstSameItemSwap(CursorInventory walk, SlotTarget target) {
        for (int cell = 0; cell < walk.size(); cell++) {
            SlotTarget.SlotState now = walk.at(cell);
            if (!now.isOccupied() || isRight(now, target.at(cell))) {
                continue;
            }
            int partner = wants(walk, target, now);
            if (partner >= 0 && now.item().equals(walk.itemAt(partner))) {
                return cell;
            }
        }
        return -1;
    }

    /**
     * Exchanges a partial stack and a full stack of one item by way of the cursor:
     * the fuller cell is lifted, merged into the emptier one, and the remainder
     * lands in the cell the lift emptied.
     */
    private static void swapSameItem(CursorInventory walk, SlotTarget target, List<Click> clicks,
            int cell) {
        int partner = wants(walk, target, walk.at(cell));
        int fuller = walk.countAt(cell) >= walk.countAt(partner) ? cell : partner;
        int emptier = fuller == cell ? partner : cell;
        click(walk, clicks, Click.left(fuller));
        click(walk, clicks, Click.left(emptier));
        if (walk.carriedItem() != null) {
            click(walk, clicks, Click.left(fuller));
        }
    }

    /**
     * Carries a stack to the cell that wants it, taking that cell's stack along,
     * until the chain closes on the cell the walk emptied.
     *
     * <p>The cell emptied first is wrong like any other — the target wants a stack
     * there and it is empty — so the closing move needs no special case: the last
     * stack carried is the one that cell wants, and {@link #wants} finds it.
     */
    private static void followCycle(CursorInventory walk, SlotTarget target, List<Click> clicks,
            int wrong) {
        int lift = walk.at(wrong).isOccupied()
                ? wrong
                : firstCellHolding(walk, target, target.at(wrong), wrong);
        if (lift < 0) {
            return;
        }
        click(walk, clicks, Click.left(lift));
        int guard = 8 * walk.size() + 64;
        while (walk.carriedItem() != null && guard-- > 0) {
            SlotTarget.SlotState carried =
                    new SlotTarget.SlotState(walk.carriedItem(), walk.carriedCount());
            int home = wants(walk, target, carried);
            if (home < 0) {
                return;
            }
            click(walk, clicks, new Click(home, walk.exchangeButtonAt(home)));
        }
    }

    /** The first wrong cell holding exactly the stack the target fills {@code want} with. */
    private static int firstCellHolding(CursorInventory walk, SlotTarget target,
            SlotTarget.SlotState want, int excluded) {
        for (int cell = 0; cell < walk.size(); cell++) {
            if (cell == excluded || isRight(walk.at(cell), target.at(cell))) {
                continue;
            }
            SlotTarget.SlotState now = walk.at(cell);
            if (now.isOccupied() && want.item().equals(now.item())
                    && want.count() == now.count()) {
                return cell;
            }
        }
        return -1;
    }

    /** The wrong cell the target fills with exactly this stack. */
    private static int wants(CursorInventory walk, SlotTarget target,
            SlotTarget.SlotState stack) {
        for (int cell = 0; cell < walk.size(); cell++) {
            SlotTarget.SlotState there = target.at(cell);
            if (there.isOccupied() && there.item().equals(stack.item())
                    && there.count() == stack.count() && !isRight(walk.at(cell), there)) {
                return cell;
            }
        }
        return -1;
    }

    private static int firstWrongCell(CursorInventory walk, SlotTarget target) {
        for (int cell = 0; cell < walk.size(); cell++) {
            if (!isRight(walk.at(cell), target.at(cell))) {
                return cell;
            }
        }
        return -1;
    }

    private static void click(CursorInventory walk, List<Click> clicks, Click click) {
        walk.apply(click);
        clicks.add(click);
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

    /** The items present, in the order their first cell appears. */
    private static List<StackKey> distinctItems(CursorInventory walk) {
        Map<StackKey, Boolean> seen = new LinkedHashMap<>();
        for (int cell = 0; cell < walk.size(); cell++) {
            StackKey item = walk.itemAt(cell);
            if (item != null) {
                seen.putIfAbsent(item, Boolean.TRUE);
            }
        }
        return List.copyOf(seen.keySet());
    }

    private static List<Integer> cellsOf(CursorInventory walk, StackKey item) {
        List<Integer> cells = new ArrayList<>();
        for (int cell = 0; cell < walk.size(); cell++) {
            if (item.equals(walk.itemAt(cell))) {
                cells.add(cell);
            }
        }
        return cells;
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
