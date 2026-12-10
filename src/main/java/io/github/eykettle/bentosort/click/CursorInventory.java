package io.github.eykettle.bentosort.click;

import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.SlotTarget;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * What a container and the player's cursor hold, under the click rules the game
 * applies when both are on screen.
 *
 * <p>The cursor is the only place a stack can rest between two clicks. Every
 * rearrangement the mod performs is therefore a walk over this model: pick a
 * stack up, put it down where it belongs, carry what that displaced onward. A
 * plan that is checked here is checked against the same rules the server
 * applies, so a plan that ends at the target here ends at the target in game.
 *
 * <p>Only the primary and secondary pickup clicks are modelled, because they are
 * the only ones a sort needs: every other click in the game moves a stack
 * somewhere the player did not point at.
 */
public final class CursorInventory {

    private final StackKey[] items;
    private final int[] counts;
    private final ToIntFunction<StackKey> maxStackSizeOf;
    private final ClickRules rules;
    private StackKey carriedItem;
    private int carriedCount;

    private CursorInventory(int cellCount, ClickRules rules) {
        this.items = new StackKey[cellCount];
        this.counts = new int[cellCount];
        this.rules = rules;
        this.maxStackSizeOf = rules.limits();
    }

    /** A model with the ordinary pickup rules. */
    public static CursorInventory holding(List<SlotTarget.SlotState> cells,
            ToIntFunction<StackKey> maxStackSizeOf) {
        return holding(cells, ClickRules.ordinary(maxStackSizeOf));
    }

    /** A model with the click behavior captured for this operation. */
    public static CursorInventory holding(List<SlotTarget.SlotState> cells, ClickRules rules) {
        CursorInventory inventory = new CursorInventory(cells.size(), rules);
        for (int cell = 0; cell < cells.size(); cell++) {
            SlotTarget.SlotState state = cells.get(cell);
            inventory.items[cell] = state.item();
            inventory.counts[cell] = state.count();
        }
        return inventory;
    }

    public int size() {
        return items.length;
    }

    /**
     * A copy of this container and its cursor, for trying a click without
     * committing it.
     */
    CursorInventory copy() {
        CursorInventory copy = new CursorInventory(items.length, rules);
        System.arraycopy(items, 0, copy.items, 0, items.length);
        System.arraycopy(counts, 0, copy.counts, 0, counts.length);
        copy.carriedItem = carriedItem;
        copy.carriedCount = carriedCount;
        return copy;
    }

    public StackKey itemAt(int cell) {
        return items[cell];
    }

    public int countAt(int cell) {
        return counts[cell];
    }

    public SlotTarget.SlotState at(int cell) {
        return items[cell] == null
                ? SlotTarget.SlotState.EMPTY
                : new SlotTarget.SlotState(items[cell], counts[cell]);
    }

    /** A copy of the container's contents, cursor excluded. */
    public List<SlotTarget.SlotState> cells() {
        List<SlotTarget.SlotState> snapshot = new ArrayList<>(items.length);
        for (int cell = 0; cell < items.length; cell++) {
            snapshot.add(at(cell));
        }
        return List.copyOf(snapshot);
    }

    public StackKey carriedItem() {
        return carriedItem;
    }

    public int carriedCount() {
        return carriedCount;
    }

    public SlotTarget.SlotState carried() {
        return carriedItem == null ? SlotTarget.SlotState.EMPTY
                : new SlotTarget.SlotState(carriedItem, carriedCount);
    }

    public ClickButton exchangeButtonAt(int cell) {
        return rules.exchangeButton(at(cell), carried());
    }

    /** Applies clicks in the order a plan states them. */
    public void applyAll(List<Click> clicks) {
        for (Click click : clicks) {
            apply(click);
        }
    }

    public void apply(Click click) {
        if (click.button() == ClickButton.LEFT) {
            leftClick(click.cell());
        } else {
            rightClick(click.cell());
        }
    }

    public void leftClick(int cell) {
        requireCell(cell);
        requirePermitted(Click.left(cell));
        if (carriedItem == null) {
            takeWholeCell(cell);
            return;
        }
        if (items[cell] == null) {
            putWholeCarriedDown(cell);
            return;
        }
        if (!items[cell].equals(carriedItem)) {
            swapWithCell(cell);
            return;
        }
        mergeIntoCell(cell);
    }

    /**
     * The secondary click: takes half a stack, or puts exactly one item down. A
     * sort uses it to leave a counted amount behind and carry the rest onward,
     * which the primary click cannot do because it always moves a whole stack.
     */
    public void rightClick(int cell) {
        requireCell(cell);
        requirePermitted(new Click(cell, ClickButton.RIGHT));
        if (carriedItem == null) {
            if (items[cell] == null) {
                return;
            }
            int half = (counts[cell] + 1) / 2;
            carriedItem = items[cell];
            carriedCount = half;
            counts[cell] -= half;
            if (counts[cell] == 0) {
                items[cell] = null;
            }
            return;
        }
        if (items[cell] == null) {
            items[cell] = carriedItem;
            counts[cell] = 1;
            carriedCount--;
            clearCarriedIfSpent();
            return;
        }
        if (!items[cell].equals(carriedItem)) {
            if (carriedCount <= maxStackSizeOf.applyAsInt(carriedItem)) {
                swapWithCell(cell);
            }
            return;
        }
        if (counts[cell] >= maxStackSizeOf.applyAsInt(items[cell])) {
            return;
        }
        counts[cell]++;
        carriedCount--;
        clearCarriedIfSpent();
    }

    private void requirePermitted(Click click) {
        if (!rules.permits(click, at(click.cell()), carried())) {
            throw new UnsupportedOperationException("the pickup gesture would change bundle cargo");
        }
    }

    private void takeWholeCell(int cell) {
        if (items[cell] == null) {
            return;
        }
        carriedItem = items[cell];
        carriedCount = counts[cell];
        items[cell] = null;
        counts[cell] = 0;
    }

    private void putWholeCarriedDown(int cell) {
        items[cell] = carriedItem;
        counts[cell] = carriedCount;
        carriedItem = null;
        carriedCount = 0;
    }

    private void swapWithCell(int cell) {
        StackKey cellItem = items[cell];
        int cellCount = counts[cell];
        items[cell] = carriedItem;
        counts[cell] = carriedCount;
        carriedItem = cellItem;
        carriedCount = cellCount;
    }

    private void mergeIntoCell(int cell) {
        int max = maxStackSizeOf.applyAsInt(items[cell]);
        int room = max - counts[cell];
        int moved = Math.min(room, carriedCount);
        counts[cell] += moved;
        carriedCount -= moved;
        clearCarriedIfSpent();
    }

    private void clearCarriedIfSpent() {
        if (carriedCount == 0) {
            carriedItem = null;
        }
    }

    private void requireCell(int cell) {
        if (cell < 0 || cell >= items.length) {
            throw new IndexOutOfBoundsException(
                    "cell " + cell + " outside 0.." + (items.length - 1));
        }
    }

    /** Whether this container and its cursor now hold exactly the target. */
    public boolean matches(SlotTarget target) {
        if (carriedItem != null) {
            return false;
        }
        for (int cell = 0; cell < items.length; cell++) {
            SlotTarget.SlotState want = target.at(cell);
            if (want.isOccupied() != (items[cell] != null)) {
                return false;
            }
            if (items[cell] != null && !items[cell].equals(want.item())) {
                return false;
            }
            if (counts[cell] != want.count()) {
                return false;
            }
        }
        return true;
    }
}
