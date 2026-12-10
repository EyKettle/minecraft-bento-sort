package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMembership;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.FamilyResolver;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.ContainerShape;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;

class LayoutPlannerTest {

    private static final List<String> TAG_PREFIXES = List.of("c:ingots/", "c:storage_blocks/");

    private static final TagIndex TAGS = new MapTagIndex(Map.of(
            "iron_ingot", Set.of("c:ingots/iron"),
            "iron_block", Set.of("c:storage_blocks/iron"),
            "gold_ingot", Set.of("c:ingots/gold"),
            "gold_block", Set.of("c:storage_blocks/gold")));

    @Test
    void aContainerWithRoomKeepsEveryItemTypeInItsOwnRegion() {
        LayoutPlanner planner = planner(new ContainerShape(9, 3));

        LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner.arrange(List.of(
                        stack("iron_ingot", 64), stack("iron_block", 64), stack("iron_nugget", 64))));

        assertEquals(CompressionLevel.SEPARATE, result.level());
        assertEquals(3, result.placement().occupiedRegionCount());
        assertFalse(result.overflowed());
    }

    @Test
    void tooManyFormTypesFoldsFamiliesBeforeDroppingAnything() {
        // Nine regions hold nine item types; ten types need the family to fold.
        LayoutPlanner planner = planner(new ContainerShape(9, 3));
        List<ItemStackSpec> contents = List.of(
                stack("iron_ingot", 64), stack("iron_block", 64), stack("iron_nugget", 64),
                stack("gold_ingot", 64), stack("gold_block", 64), stack("gold_nugget", 64),
                stack("copper_ingot", 64), stack("copper_block", 64),
                stack("zinc_ingot", 64), stack("zinc_block", 64));

        LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner.arrange(contents));

        assertTrue(result.placement().fits());
        assertEquals(CompressionLevel.FAMILY, result.level());
    }

    @Test
    void foldingHappensOnlyWhenTheContainerWouldOtherwiseOverflow() {
        LayoutPlanner planner = planner(new ContainerShape(9, 3));

        assertEquals(CompressionLevel.SEPARATE, assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner.arrange(List.of(
                        stack("iron_ingot", 64), stack("gold_ingot", 64)))).level());
        assertEquals(CompressionLevel.FAMILY, assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner.arrange(List.of(
                        stack("iron_ingot", 64), stack("iron_block", 64), stack("iron_nugget", 64),
                        stack("gold_ingot", 64), stack("gold_block", 64), stack("gold_nugget", 64),
                        stack("copper_ingot", 64), stack("copper_block", 64),
                        stack("zinc_ingot", 64), stack("zinc_block", 64)))).level());
    }

    @Test
    void aFamilySharesOneRegionOnceFolded() {
        LayoutPlanner planner = planner(new ContainerShape(9, 3));

        LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner.arrange(List.of(
                        stack("iron_ingot", 64), stack("iron_block", 64), stack("iron_nugget", 64),
                        stack("gold_ingot", 64), stack("gold_block", 64), stack("gold_nugget", 64),
                        stack("copper_ingot", 64), stack("copper_block", 64),
                        stack("zinc_ingot", 64), stack("zinc_block", 64))));

        assertEquals(CompressionLevel.FAMILY, result.level());
        List<RegionContent> contents = result.placement().contents();
        assertTrue(contents.get(0).fills().size() >= 2,
                "a folded group must share the first region");
        java.util.Set<String> firstRegionFamilies = contents.get(0).fills().stream()
                .map(fill -> fill.item().item().path().substring(
                        0, fill.item().item().path().indexOf('_')))
                .collect(java.util.stream.Collectors.toSet());
        assertEquals(1, firstRegionFamilies.size(),
                "one region must not hold two families: " + firstRegionFamilies);
    }

    @Test
    void everyGroupStepsUpTogetherRatherThanSomeFoldingAndOthersNot() {
        LayoutPlanner planner = planner(new ContainerShape(9, 3));

        List<StackGroup> groups = planner.group(List.of(
                stack("iron_ingot", 64), stack("iron_block", 64),
                stack("gold_ingot", 64), stack("gold_block", 64)),
                CompressionLevel.FAMILY).orElseThrow();

        assertEquals(2, groups.size(), "families fold into one group each");
        assertTrue(groups.stream().allMatch(group -> group.itemTypeCount() == 2));
    }

    @Test
    void anItemTheTagsDoNotCoverKeepsItsFamilyEvenAtTheTightestLevel() {
        LayoutPlanner planner = planner(new ContainerShape(9, 3));

        List<StackGroup> groups = planner.group(List.of(
                stack("iron_ingot", 64), stack("iron_ingot", 64)),
                CompressionLevel.TAG_GROUP).orElseThrow();

        assertEquals(1, groups.size());
    }

    @Test
    void aContainerTooSmallForEveryLevelReportsOverflow() {
        // Three regions cannot hold a quantity needing four stacks of cells.
        LayoutPlanner planner = planner(new ContainerShape(1, 3));

        LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner.arrange(List.of(stack("iron_ingot", 64 * 4))));

        assertTrue(result.overflowed());
        assertFalse(result.placement().fits());
        assertEquals(List.of("iron"), result.placement().unplacedGroups(),
                "at the tightest level a group is named by its family");
    }

    @Test
    void anEmptyContainerArrangesWithoutOverflow() {
        LayoutPlanner planner = planner(new ContainerShape(9, 3));

        LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner.arrange(List.of()));

        assertEquals(CompressionLevel.SEPARATE, result.level());
        assertEquals(0, result.placement().occupiedRegionCount());
    }

    @Test
    void familyOrderDecidesWhichFamilyGetsTheFirstRegion() {
        FamilyOrder goldFirst = new FamilyOrder(List.of(
                FamilyId.of("gold"), FamilyId.of("iron")));
        LayoutPlanner planner = new LayoutPlanner(
                new ContainerShape(9, 3),
                FamilyResolverChain.defaultOrder(TAGS, TAG_PREFIXES, List.of()),
                goldFirst, TAGS, TAG_PREFIXES, RegionWidthPolicy.GREEDY);

        SlotTarget target = planner.target(List.of(
                stack("iron_ingot", 64), stack("gold_ingot", 64))).orElseThrow();

        assertEquals("gold_ingot", target.itemAt(0).orElseThrow().item().path());
    }

    @Test
    void unlistedFamiliesSortAfterEveryListedOne() {
        FamilyOrder goldFirst = new FamilyOrder(List.of(FamilyId.of("gold")));
        LayoutPlanner planner = new LayoutPlanner(
                new ContainerShape(9, 3),
                FamilyResolverChain.defaultOrder(TAGS, TAG_PREFIXES, List.of()),
                goldFirst, TAGS, TAG_PREFIXES, RegionWidthPolicy.GREEDY);

        SlotTarget target = planner.target(List.of(
                stack("zinc_ingot", 64), stack("gold_ingot", 64))).orElseThrow();

        assertEquals("gold_ingot", target.itemAt(0).orElseThrow().item().path());
        assertEquals("zinc_ingot", target.itemAt(9).orElseThrow().item().path());
    }

    @Test
    void aHandWrittenTableCanCarryAFamilyNoTagNames() {
        FamilyResolverChain chain = FamilyResolverChain.defaultOrder(TAGS, TAG_PREFIXES, List.of(
                new FamilyMembership(ItemId.parse("minecraft:redstone"), FamilyId.of("redstone"))));
        LayoutPlanner planner = new LayoutPlanner(new ContainerShape(9, 3), chain,
                FamilyOrder.empty(), TAGS, TAG_PREFIXES, RegionWidthPolicy.GREEDY);

        SlotTarget target = planner.target(List.of(stack("redstone", 64))).orElseThrow();

        assertEquals("redstone", target.itemAt(0).orElseThrow().item().path());
    }

    @Test
    void theSameContentsAlwaysProduceTheSameLayout() {
        LayoutPlanner planner = planner(new ContainerShape(9, 3));
        List<ItemStackSpec> contents = List.of(
                stack("gold_block", 64), stack("iron_nugget", 64), stack("iron_ingot", 64),
                stack("gold_ingot", 64), stack("iron_block", 64), stack("gold_nugget", 64),
                stack("copper_ingot", 64), stack("copper_block", 64),
                stack("zinc_ingot", 64), stack("zinc_block", 64));

        SlotTarget first = planner.target(contents).orElseThrow();
        SlotTarget second = planner.target(contents).orElseThrow();

        assertEquals(first.cells(), second.cells());
    }

    @Test
    void compressionNeverReordersFamilies() {
        LayoutPlanner planner = planner(new ContainerShape(9, 3));
        List<ItemStackSpec> contents = List.of(
                stack("zinc_ingot", 64), stack("iron_ingot", 64), stack("gold_ingot", 64),
                stack("iron_block", 64), stack("gold_block", 64), stack("zinc_block", 64));

        List<String> separateOrder = familySequence(planner, contents, CompressionLevel.SEPARATE);
        List<String> foldedOrder = familySequence(planner, contents, CompressionLevel.FAMILY);

        assertEquals(separateOrder.stream().distinct().toList(), foldedOrder,
                "folding merges neighbours; it must not move a family past another");
    }

    private static List<String> familySequence(LayoutPlanner planner, List<ItemStackSpec> contents,
            CompressionLevel level) {
        return planner.group(contents, level).orElseThrow().stream()
                .map(group -> group.items().getFirst().item().path()
                        .substring(0, group.items().getFirst().item().path().indexOf('_')))
                .toList();
    }

    private static LayoutPlanner planner(ContainerShape shape) {
        return new LayoutPlanner(shape,
                FamilyResolverChain.defaultOrder(TAGS, TAG_PREFIXES, List.of()),
                FamilyOrder.empty(), TAGS, TAG_PREFIXES, RegionWidthPolicy.GREEDY);
    }

    private static ItemStackSpec stack(String path, int count) {
        return ItemStackSpec.of(ItemId.parse("minecraft:" + path), count, 64);
    }

    private record MapTagIndex(Map<String, Set<String>> byPath) implements TagIndex {

        @Override
        public Set<String> tagsOf(ItemId item) {
            return byPath.getOrDefault(item.path(), Set.of());
        }
    }

    @Test
    void anUnmatchedItemHasNoPlacementOrImplicitFallback() {
        FamilyResolver declining = new FamilyResolver() {
            @Override
            public Optional<FamilyId> resolve(ItemId item) {
                return Optional.empty();
            }

            @Override
            public String kind() {
                return "declining";
            }
        };
        FamilyResolverChain empty = new FamilyResolverChain(List.of(declining));
        LayoutPlanner planner = new LayoutPlanner(new ContainerShape(9, 3), empty,
                FamilyOrder.empty(), TAGS, TAG_PREFIXES, RegionWidthPolicy.GREEDY);
        List<ItemStackSpec> contents = List.of(stack("iron_ingot", 64));

        var refusal = assertInstanceOf(LayoutPlanner.Result.Unresolved.class,
                planner.arrange(contents));
        assertEquals(List.of(ItemId.parse("minecraft:iron_ingot")), refusal.items());
        assertTrue(planner.target(contents).isEmpty());
        assertTrue(planner.targetWithin(3, contents).isEmpty());
        assertTrue(planner.group(contents, CompressionLevel.SEPARATE).isEmpty());
    }
}
