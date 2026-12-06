package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import java.util.List;
import java.util.Set;

/**
 * Everything a layout needs to know that comes from the player's configuration
 * rather than from the container being sorted.
 *
 * <p>Grouped into one value so a caller hands over one thing: which chain names a
 * family, which order families sit in, which tags are known, which tag prefixes
 * may form a group, which of the game's category pages an item is on, how the
 * container's width is cut, how tightly a container with room to spare is packed,
 * whether opening one sorts it, what to do with a stack moved between containers, and
 * whether a screen this mod does not know may be sorted. A container shape is not part
 * of it, because the same settings lay out a chest and a hopper the moment a shape
 * arrives.
 */
public record LayoutSettings(
        FamilyResolverChain families,
        FamilyOrder order,
        TagIndex tags,
        List<String> groupTagPrefixes,
        RegionWidthPolicy widthPolicy,
        CompactMode compact,
        ItemGroups itemGroups,
        boolean sortOnOpen,
        DepositMode depositMode,
        boolean sortUnknownMenus) {

    public LayoutSettings {
        if (families == null || order == null || tags == null || groupTagPrefixes == null
                || widthPolicy == null || compact == null || itemGroups == null
                || depositMode == null) {
            throw new IllegalArgumentException("no part of the settings may be null");
        }
        groupTagPrefixes = List.copyOf(groupTagPrefixes);
    }

    /** Settings that name every item's family by its registry name and nothing else. */
    public static LayoutSettings defaults() {
        return new LayoutSettings(
                FamilyResolverChain.defaultOrder(item -> Set.of(), List.of(), List.of()),
                FamilyOrder.empty(),
                item -> Set.of(),
                List.of(),
                RegionWidthPolicy.GREEDY,
                CompactMode.AUTO,
                ItemGroups.NONE,
                false,
                DepositMode.OFF,
                true);
    }

    /** A planner for a container of this shape. */
    public LayoutPlanner plannerFor(ContainerShape shape) {
        return new LayoutPlanner(
                shape, families, order, tags, groupTagPrefixes, widthPolicy, compact, itemGroups);
    }

    /** The regions of a container of this shape, cut the way these settings cut them. */
    public RegionLayout layoutOf(ContainerShape shape) {
        return RegionLayout.of(shape, widthPolicy);
    }
}
