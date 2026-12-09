package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Turns a container's contents into a layout, compressing only as far as it must.
 *
 * <p>Contents are grouped at the starting level — {@link CompactMode#AUTO} starts at
 * {@link CompressionLevel#SEPARATE}, where each item type holds its own region, and
 * the other modes start further in. If that does not fit, every group is regrouped
 * together at the next level and the container is laid out again; the first level
 * that fits is the layout. No level folds only part of the container, so a player
 * who reads one box correctly reads the next box the same way.
 *
 * <p>Family and registry-item order is shared across containers. Component equality
 * supplies no order, so variants of the same item keep their input order rather
 * than deriving a rank from diagnostic text.
 */
public final class LayoutPlanner {

    /** The tag prefixes whose tag a group belongs to at {@link CompressionLevel#TAG_GROUP}. */
    private final List<String> groupTagPrefixes;

    private final ContainerShape shape;
    private final FamilyResolverChain families;
    private final FamilyOrder order;
    private final TagIndex tags;
    private final RegionWidthPolicy widthPolicy;
    private final CompactMode compact;
    private final ItemGroups itemGroups;
    private final FrozenCells frozen;

    /** A planner that folds only when the container has no room, and knows no categories. */
    public LayoutPlanner(ContainerShape shape, FamilyResolverChain families, FamilyOrder order,
            TagIndex tags, List<String> groupTagPrefixes, RegionWidthPolicy widthPolicy) {
        this(shape, families, order, tags, groupTagPrefixes, widthPolicy, CompactMode.AUTO,
                ItemGroups.NONE);
    }

    /** A planner that folds only when the container has no room. */
    public LayoutPlanner(ContainerShape shape, FamilyResolverChain families, FamilyOrder order,
            TagIndex tags, List<String> groupTagPrefixes, RegionWidthPolicy widthPolicy,
            CompactMode compact) {
        this(shape, families, order, tags, groupTagPrefixes, widthPolicy, compact,
                ItemGroups.NONE);
    }

    public LayoutPlanner(ContainerShape shape, FamilyResolverChain families, FamilyOrder order,
            TagIndex tags, List<String> groupTagPrefixes, RegionWidthPolicy widthPolicy,
            CompactMode compact, ItemGroups groups) {
        this(shape, families, order, tags, groupTagPrefixes, widthPolicy, compact, groups,
                FrozenCells.none());
    }

    private LayoutPlanner(ContainerShape shape, FamilyResolverChain families, FamilyOrder order,
            TagIndex tags, List<String> groupTagPrefixes, RegionWidthPolicy widthPolicy,
            CompactMode compact, ItemGroups groups, FrozenCells frozen) {
        this.shape = shape;
        this.families = families;
        this.order = order;
        this.tags = tags;
        this.groupTagPrefixes = List.copyOf(groupTagPrefixes);
        this.widthPolicy = widthPolicy;
        this.compact = compact;
        this.itemGroups = groups;
        this.frozen = frozen;
    }

    /**
     * The same planner, laying out around cells that must keep what they hold.
     *
     * <p>A frozen cell is not a cell this planner may fill, and the layout it cuts
     * leaves those cells out of every strip. The contents of a frozen cell are not
     * part of what is laid out either, so nothing is redistributed out of one.
     */
    public LayoutPlanner withFrozen(FrozenCells cells) {
        if (cells.equals(frozen)) {
            return this;
        }
        return new LayoutPlanner(shape, families, order, tags, groupTagPrefixes, widthPolicy,
                compact, itemGroups, cells);
    }

    /** The cells this planner lays out around. */
    public FrozenCells frozen() {
        return frozen;
    }

    /** The width cut this planner lays containers out with. */
    public RegionWidthPolicy widthPolicy() {
        return widthPolicy;
    }

    /** How tightly this planner packs a container that has room to spare. */
    public CompactMode compact() {
        return compact;
    }

    /**
     * The level the layout was produced at, with the layout itself.
     *
     * <p>A {@code null} level means even the tightest level left groups without
     * regions: the container cannot hold what was given to it, and the caller has
     * to let the player move something out.
     */
    public record Result(CompressionLevel level, Placement placement) {

        public boolean overflowed() {
            return level == null;
        }
    }

    /**
     * Lays out {@code contents}, starting at the player's compactness and stepping up
     * a level each time the previous one left groups without room.
     */
    public Result arrange(List<ItemStackSpec> contents) {
        return arrange(layout(), contents);
    }

    /** The first level that can hold these contents, without computing cell destinations. */
    public Optional<CompressionLevel> fittingLevel(List<ItemStackSpec> contents) {
        if (contents.stream().anyMatch(item -> families.resolve(item.item()).isEmpty())) {
            return Optional.empty();
        }
        return Optional.ofNullable(groupToFit(layout(), contents).level());
    }

    private Result arrange(RegionLayout layout, List<ItemStackSpec> contents) {
        Grouping grouping = groupToFit(layout, contents);
        return new Result(grouping.level(), Placement.place(layout, grouping.groups()));
    }

    private Grouping groupToFit(RegionLayout layout, List<ItemStackSpec> contents) {
        CompressionLevel level = compact.startingLevel();
        while (true) {
            List<StackGroup> groups = group(contents, level);
            if (Placement.fitsIn(layout, groups)) {
                return new Grouping(level, groups);
            }
            if (level.isLast()) {
                return new Grouping(null, groups);
            }
            level = level.next();
        }
    }

    /** The container's strips, with the frozen cells left out of every one of them. */
    private RegionLayout layout() {
        return RegionLayout.of(shape, widthPolicy, frozen.indices());
    }

    /** The laid-out container, or empty when no compression level made it fit. */
    public Optional<SlotTarget> target(List<ItemStackSpec> contents) {
        Result result = arrange(contents);
        return result.overflowed()
                ? Optional.empty()
                : Optional.of(SlotTarget.from(result.placement()));
    }

    /**
     * Lays out one strip's worth of contents as if that strip were the whole
     * container.
     *
     * <p>Laid out along a container one row tall, several stacks share the strip
     * instead of each demanding one of its own. Contents needing more cells than
     * the strip has come back empty rather than spilling into a neighbour the
     * player did not point at.
     *
     * @param cellCount how many cells the strip being sorted has
     */
    public Optional<SlotTarget> targetWithin(int cellCount, List<ItemStackSpec> contents) {
        if (cellCount < 1) {
            return Optional.empty();
        }
        RegionLayout strip = RegionLayout.of(new ContainerShape(cellCount, 1));
        Result result = arrange(strip, contents);
        return result.overflowed() ? Optional.empty()
                : Optional.of(SlotTarget.from(result.placement()));
    }

    /**
     * Groups the contents at one compression level, in family order.
     *
     * <p>At {@link CompressionLevel#SEPARATE} each item type is its own group. At
     * {@link CompressionLevel#FAMILY} the groups are families. At
     * {@link CompressionLevel#TAG_GROUP} an item joins the group of the first
     * configured tag prefix it carries, and an item carrying none falls back to its
     * family, so the level never degrades the grouping of an item the tags do not
     * cover.
     */
    public List<StackGroup> group(List<ItemStackSpec> contents, CompressionLevel level) {
        List<Resolved> resolved = new ArrayList<>(contents.size());
        for (ItemStackSpec item : contents) {
            FamilyId family = familyOf(item.item());
            resolved.add(new Resolved(item, family, groupKeyAt(item.stack(), family, level)));
        }
        resolved.sort(Comparator
                .comparingInt((Resolved r) -> order.indexOf(r.family()))
                .thenComparing(r -> r.group().orderKey())
                .thenComparing(r -> r.item().item().toString()));

        Map<GroupKey, List<ItemStackSpec>> grouped = new LinkedHashMap<>();
        for (Resolved r : resolved) {
            grouped.computeIfAbsent(r.group(), key -> new ArrayList<>()).add(r.item());
        }
        List<StackGroup> groups = new ArrayList<>(grouped.size());
        grouped.forEach((key, items) -> groups.add(
                new StackGroup(key.label(), familyOf(items.getFirst().item()), items)));
        return List.copyOf(groups);
    }

    private FamilyId familyOf(ItemId item) {
        return families.resolve(item)
                .orElseThrow(() -> new IllegalStateException(
                        "no resolver in the chain names a family for " + item));
    }

    /**
     * The group an item joins at one compression level.
     *
     * <p>At {@link CompressionLevel#TAG_GROUP} the widest grouping the player asked for
     * is the one that covers the most ground: a configured tag prefix when the player
     * wrote one, then the game's own category page, then the family. The order matters:
     * a tag says what a player organised the item into, a page says what the game calls
     * it, and a family is only the name it happens to start with.
     */
    public Optional<GroupKey> groupKeyOf(StackKey stack, CompressionLevel level) {
        return families.resolve(stack.item()).map(family -> groupKeyAt(stack, family, level));
    }

    private GroupKey groupKeyAt(StackKey stack, FamilyId family, CompressionLevel level) {
        return switch (level) {
            case SEPARATE -> GroupKey.stack(stack);
            case FAMILY -> GroupKey.shared(family.toString());
            case TAG_GROUP -> GroupKey.shared(tagGroupOf(stack.item())
                    .or(() -> pageGroupOf(stack.item()))
                    .orElse(family.toString()));
        };
    }

    /** The category page this item is shown under, when the game names one. */
    private Optional<String> pageGroupOf(ItemId item) {
        return itemGroups.pagesOf(item).stream().findFirst();
    }
    private Optional<String> tagGroupOf(ItemId item) {
        Set<String> itemTags = tags.tagsOf(item);
        for (String prefix : groupTagPrefixes) {
            for (String tag : itemTags) {
                if (tag.startsWith(prefix) && tag.length() > prefix.length()) {
                    return Optional.of(tag.substring(prefix.length()));
                }
            }
        }
        return Optional.empty();
    }

    private record Grouping(CompressionLevel level, List<StackGroup> groups) {}

    private record Resolved(ItemStackSpec item, FamilyId family, GroupKey group) {}
}
