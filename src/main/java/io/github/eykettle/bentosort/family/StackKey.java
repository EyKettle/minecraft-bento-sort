package io.github.eykettle.bentosort.family;

/**
 * The identity of a stack that may be merged with another.
 *
 * <p>An item's registry name does not decide whether two stacks merge. Two
 * diamond pickaxes at different durability are the same {@link ItemId} and still
 * never merge; so do a named ingot and a plain one. The game compares the item
 * and every component on it, so a mergeable kind needs both halves.
 *
 * <p>The {@code variant} is opaque to this package and to the planner: whoever
 * reads the game's stacks supplies it, and must supply the same string for two
 * stacks exactly when the game would let them merge. An empty variant means the
 * plain item, which is every stack that carries no components.
 *
 * @param item    the registry item
 * @param variant what distinguishes this stack from the same item's plain form
 */
public record StackKey(ItemId item, String variant) {

    public StackKey {
        if (item == null) {
            throw new IllegalArgumentException("item must not be null");
        }
        if (variant == null) {
            throw new IllegalArgumentException("variant must not be null; use \"\" for plain");
        }
    }

    /** The plain form of an item, with nothing on it. */
    public static StackKey of(ItemId item) {
        return new StackKey(item, "");
    }

    public static StackKey parse(String registryName) {
        return of(ItemId.parse(registryName));
    }

    public boolean isPlain() {
        return variant.isEmpty();
    }

    @Override
    public String toString() {
        return variant.isEmpty() ? item.toString() : item + "[" + variant + "]";
    }
}
