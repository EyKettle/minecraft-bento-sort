package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.Region;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.ToIntFunction;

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

    /** Classification values for one operation; never retained by this planner. */
    public LayoutFacts beginOperation() {
        return new LayoutFacts(families, order, tags, groupTagPrefixes, itemGroups);
    }

    /** A layout attempt or the normal refusal to classify unmatched contents. */
    public sealed interface Result {

        record Layout(CompressionLevel level, Placement placement) implements Result {
            public Layout {
                Objects.requireNonNull(placement, "placement");
            }

            public boolean overflowed() {
                return level == null;
            }
        }

        record Unresolved(List<ItemId> items) implements Result {
            public Unresolved {
                items = List.copyOf(items);
                if (items.isEmpty()) {
                    throw new IllegalArgumentException("an unresolved result needs an item");
                }
            }
        }
    }

    /** Starts at the player's compactness and steps up only when the contents do not fit. */
    public Result arrange(List<ItemStackSpec> contents) {
        return arrange(layout(), contents, beginOperation());
    }

    /**
     * Reads movable cells in the same order the layout fills them. Variants tied
     * on item order would otherwise rotate on each sort across a column boundary.
     * A new arrival follows the existing variants, or is empty for a manual sort.
     */
    public Result arrangeCells(List<SlotState> cells, SlotState incoming,
            ToIntFunction<StackKey> maxStackSizeOf) {
        RegionLayout layout = layout();
        List<SlotState> ordered = new ArrayList<>(cells.size() + 1);
        for (Region region : layout.regions()) {
            for (int cell : region.cellIndices()) {
                ordered.add(cells.get(cell));
            }
        }
        ordered.add(incoming);
        return arrange(layout, ContainerContents.of(ordered, maxStackSizeOf), beginOperation());
    }

    /** The first fitting level, without computing cell destinations. */
    public Optional<CompressionLevel> fittingLevel(List<ItemStackSpec> contents) {
        return fittingLevel(contents, beginOperation());
    }

    /** Uses the same classification values as the rest of this operation. */
    public Optional<CompressionLevel> fittingLevel(List<ItemStackSpec> contents, LayoutFacts facts) {
        if (!facts.unresolvedIn(contents).isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(groupToFit(layout(), contents, facts).level());
    }

    private Result arrange(RegionLayout layout, List<ItemStackSpec> contents, LayoutFacts facts) {
        List<ItemId> unresolved = facts.unresolvedIn(contents);
        if (!unresolved.isEmpty()) {
            return new Result.Unresolved(unresolved);
        }
        Grouping grouping = groupToFit(layout, contents, facts);
        return new Result.Layout(grouping.level(), Placement.place(layout, grouping.groups()));
    }

    private Grouping groupToFit(RegionLayout layout, List<ItemStackSpec> contents,
            LayoutFacts facts) {
        CompressionLevel level = compact.startingLevel();
        while (true) {
            List<StackGroup> groups = group(contents, level, facts);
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

    /** A target only when the contents are classified and fit the container. */
    public Optional<SlotTarget> target(List<ItemStackSpec> contents) {
        return targetOf(arrange(contents));
    }

    /** Lays out one strip without spilling into a neighbour. */
    public Optional<SlotTarget> targetWithin(int cellCount, List<ItemStackSpec> contents) {
        if (cellCount < 1) {
            return Optional.empty();
        }
        RegionLayout strip = RegionLayout.of(new ContainerShape(cellCount, 1));
        return targetOf(arrange(strip, contents, beginOperation()));
    }

    private static Optional<SlotTarget> targetOf(Result result) {
        if (result instanceof Result.Layout layout && !layout.overflowed()) {
            return Optional.of(SlotTarget.from(layout.placement()));
        }
        return Optional.empty();
    }

    /** Groups one level, or declines contents the configured chain cannot classify. */
    public Optional<List<StackGroup>> group(List<ItemStackSpec> contents, CompressionLevel level) {
        LayoutFacts facts = beginOperation();
        return facts.unresolvedIn(contents).isEmpty()
                ? Optional.of(group(contents, level, facts)) : Optional.empty();
    }

    private List<StackGroup> group(List<ItemStackSpec> contents, CompressionLevel level,
            LayoutFacts facts) {
        List<Resolved> resolved = new ArrayList<>(contents.size());
        for (ItemStackSpec item : contents) {
            resolved.add(new Resolved(item, facts.orderOf(item.item()),
                    facts.groupKeyOf(item.stack(), level).orElseThrow()));
        }
        resolved.sort(Comparator.comparingInt(Resolved::order)
                .thenComparing(r -> r.group().orderKey())
                .thenComparing(r -> r.item().item().toString()));

        Map<GroupKey, List<ItemStackSpec>> grouped = new LinkedHashMap<>();
        for (Resolved r : resolved) {
            grouped.computeIfAbsent(r.group(), key -> new ArrayList<>()).add(r.item());
        }
        List<StackGroup> groups = new ArrayList<>(grouped.size());
        grouped.forEach((key, items) -> groups.add(new StackGroup(key.label(),
                facts.familyOf(items.getFirst().item()).orElseThrow(), items)));
        return List.copyOf(groups);
    }

    /** A standalone classification query, with its own operation lifetime. */
    public Optional<GroupKey> groupKeyOf(StackKey stack, CompressionLevel level) {
        return beginOperation().groupKeyOf(stack, level);
    }

    private record Grouping(CompressionLevel level, List<StackGroup> groups) {}

    private record Resolved(ItemStackSpec item, int order, GroupKey group) {}
}
