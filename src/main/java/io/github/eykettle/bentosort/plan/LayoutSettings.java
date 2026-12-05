package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.layout.RegionLayout;
import java.util.List;
import java.util.Set;

/**
 * Everything a layout needs to know that comes from the player's configuration
 * rather than from the container being sorted.
 *
 * <p>Grouped into one value so a caller hands over one thing: which chain names a
 * family, which order families sit in, which tags are known, and which tag
 * prefixes may form a group. A container shape is not part of it, because the
 * same settings lay out a chest and a hopper the moment a shape arrives.
 */
public record LayoutSettings(
        FamilyResolverChain families,
        FamilyOrder order,
        TagIndex tags,
        List<String> groupTagPrefixes) {

    public LayoutSettings {
        if (families == null || order == null || tags == null || groupTagPrefixes == null) {
            throw new IllegalArgumentException("no part of the settings may be null");
        }
        groupTagPrefixes = List.copyOf(groupTagPrefixes);
    }

    /** Settings that name every item's family by its registry name and nothing else. */
    public static LayoutSettings defaults() {
        return new LayoutSettings(
                FamilyResolverChain.defaultOrder(item -> java.util.Set.of(), List.of(), List.of()),
                FamilyOrder.empty(),
                item -> java.util.Set.of(),
                List.of());
    }

    /** A planner for a container of this shape. */
    public LayoutPlanner plannerFor(ContainerShape shape) {
        return new LayoutPlanner(shape, families, order, tags, groupTagPrefixes);
    }
}
