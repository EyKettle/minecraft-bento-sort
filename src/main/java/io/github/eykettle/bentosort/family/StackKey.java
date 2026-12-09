package io.github.eykettle.bentosort.family;

/** A stack kind, with component equality supplied by its immutable input value. */
public record StackKey(ItemId item, Variant variant) {

    /** Description is for display only; implementations own equality and hashing. */
    public interface Variant {
        boolean isPlain();
        String description();
    }

    private record NamedVariant(String description) implements Variant {
        private NamedVariant {
            if (description == null) {
                throw new IllegalArgumentException("variant must not be null");
            }
        }

        @Override
        public boolean isPlain() {
            return description.isEmpty();
        }
    }

    public StackKey {
        if (item == null || variant == null) {
            throw new IllegalArgumentException("a stack key needs an item and immutable variant");
        }
    }

    /** An explicitly named variant in a game-independent model input. */
    public StackKey(ItemId item, String variant) {
        this(item, new NamedVariant(variant));
    }

    public static StackKey of(ItemId item) {
        return new StackKey(item, "");
    }

    public static StackKey parse(String registryName) {
        return of(ItemId.parse(registryName));
    }

    public boolean isPlain() {
        return variant.isPlain();
    }

    /** A description, never a grouping or observation identity. */
    @Override
    public String toString() {
        return isPlain() ? item.toString() : item + "[" + variant.description() + "]";
    }
}
