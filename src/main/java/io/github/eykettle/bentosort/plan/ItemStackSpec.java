package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;

/**
 * A quantity of one stack kind the container holds, with that stack's limit.
 *
 * <p>The limit travels with the quantity because it is not uniform: tools stack
 * to one, ender pearls to sixteen, most blocks to sixty-four. The planner needs
 * it to know how many cells a quantity occupies.
 *
 * <p>The kind is a {@link StackKey}, not an {@link ItemId}: two pickaxes at
 * different durability are one item and two kinds, and a plan that merged them
 * would be a plan the game refuses.
 */
public record ItemStackSpec(StackKey stack, int count, int maxStackSize) {

    public ItemStackSpec {
        if (stack == null) {
            throw new IllegalArgumentException("stack must not be null");
        }
        if (count < 1) {
            throw new IllegalArgumentException(
                    "count must be at least 1, was " + count + " for " + stack);
        }
        if (maxStackSize < 1) {
            throw new IllegalArgumentException(
                    "maxStackSize must be at least 1, was " + maxStackSize + " for " + stack);
        }
    }

    /** A quantity of a plain item, carrying nothing that distinguishes it. */
    public static ItemStackSpec of(ItemId item, int count, int maxStackSize) {
        return new ItemStackSpec(StackKey.of(item), count, maxStackSize);
    }

    /** The registry item, ignoring anything the stack carries on it. */
    public ItemId item() {
        return stack.item();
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
