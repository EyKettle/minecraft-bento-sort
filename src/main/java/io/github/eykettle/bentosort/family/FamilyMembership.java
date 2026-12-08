package io.github.eykettle.bentosort.family;

/** A selector joined to the family it claims for. */
public record FamilyMembership(FamilyMember member, FamilyId family) {

    public FamilyMembership(ItemId item, FamilyId family) {
        this(FamilyMember.parse(item.toString()), family);
    }

    public FamilyMembership {
        if (member == null) {
            throw new IllegalArgumentException("member must not be null");
        }
        if (family == null) {
            throw new IllegalArgumentException("family must not be null");
        }
    }
}
