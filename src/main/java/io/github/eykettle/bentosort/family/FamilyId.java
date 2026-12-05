package io.github.eykettle.bentosort.family;

/**
 * An item's family, the unit that decides which region an item's stacks occupy.
 * Families named by a tag carry the tag path; families derived from a name carry
 * the material word.
 */
public record FamilyId(String value) {

    public FamilyId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("family id must not be blank");
        }
    }

    public static FamilyId of(String value) {
        return new FamilyId(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
