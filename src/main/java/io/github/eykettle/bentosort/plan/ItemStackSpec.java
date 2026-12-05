package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.ItemId;

/**
 * A quantity of one item the container holds, with that item's stack limit.
 *
 * <p>The limit travels with the quantity because it is not uniform: tools stack
 * to one, ender pearls to sixteen, most blocks to sixty-four. The planner needs
 * it to know how many cells a quantity occupies.
 */
public record ItemStackSpec(ItemId item, int count, int maxStackSize) {

    public ItemStackSpec {
        if (item == null) {
            throw new IllegalArgumentException("item must not be null");
        }
        if (count < 1) {
            throw new IllegalArgumentException(
                    "count must be at least 1, was " + count + " for " + item);
        }
        if (maxStackSize < 1) {
            throw new IllegalArgumentException(
                    "maxStackSize must be at least 1, was " + maxStackSize + " for " + item);
        }
    }

    /** How many cells this quantity fills, the last one possibly part-full. */
    public int cellCount() {
        return (count + maxStackSize - 1) / maxStackSize;
    }

    /** The size of the stack at {@code index}, counting from zero. */
    public int stackSizeAt(int index) {
        int remaining = count - index * maxStackSize;
        return Math.min(remaining, maxStackSize);
    }
}
