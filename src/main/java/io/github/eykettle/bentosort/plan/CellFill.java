package io.github.eykettle.bentosort.plan;

/**
 * One cell of a region and the stack that goes into it.
 *
 * @param item  the stack the cell holds
 * @param count how many of it the cell holds
 */
public record CellFill(ItemStackSpec item, int count) {

    public CellFill {
        if (item == null) {
            throw new IllegalArgumentException("item must not be null");
        }
        if (count < 1) {
            throw new IllegalArgumentException("count must be at least 1, was " + count);
        }
        if (count > item.maxStackSize()) {
            throw new IllegalArgumentException(
                    "count " + count + " exceeds the stack limit of " + item.stack());
        }
    }
}
