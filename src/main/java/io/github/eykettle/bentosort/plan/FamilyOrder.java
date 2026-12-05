package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.FamilyId;
import java.util.List;

/**
 * The order families occupy regions in, most significant first.
 *
 * <p>Order is configuration because it is the part of "where is my thing" that a
 * player's own habits decide: ore families before building blocks for one player,
 * tools first for another. A family the order does not name sorts after every
 * named one, by its id, so an unlisted item still lands somewhere stable.
 */
public final class FamilyOrder {

    private final List<FamilyId> families;

    public FamilyOrder(List<FamilyId> families) {
        this.families = List.copyOf(families);
    }

    public static FamilyOrder empty() {
        return new FamilyOrder(List.of());
    }

    /** Position of {@code family} in configured order. */
    public int indexOf(FamilyId family) {
        int index = families.indexOf(family);
        return index < 0 ? families.size() : index;
    }

    public List<FamilyId> families() {
        return families;
    }
}
