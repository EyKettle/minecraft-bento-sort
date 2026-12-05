package io.github.eykettle.bentosort.family;

/** A hand-written statement that one item belongs to one family. */
public record FamilyMembership(ItemId item, FamilyId family) {

    public FamilyMembership {
        if (item == null) {
            throw new IllegalArgumentException("item must not be null");
        }
        if (family == null) {
            throw new IllegalArgumentException("family must not be null");
        }
    }
}
