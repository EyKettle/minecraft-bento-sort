package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * What each compactness setting does to a container that has room to spare, and
 * what it does to one that does not.
 *
 * <p>The rule being pinned down is that the setting chooses where the planner
 * starts, never whether it may fold: a container that cannot hold every item type
 * separately is folded in every mode, because the alternative is dropping items.
 */
class CompactModeTest {

    private static final List<String> TAG_PREFIXES = List.of("c:ingots/", "c:storage_blocks/");

    private static final TagIndex TAGS = new MapTagIndex(Map.of(
            "iron_ingot", Set.of("c:ingots/iron"),
            "iron_block", Set.of("c:storage_blocks/iron"),
            "gold_ingot", Set.of("c:ingots/gold"),
            "gold_block", Set.of("c:storage_blocks/gold")));

    private static final ContainerShape CHEST = new ContainerShape(9, 3);

    @Test
    void autoKeepsEveryItemTypeApartWhileThereIsRoom() {
        LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner(CompactMode.AUTO).arrange(twoFamilies()));

        assertEquals(CompressionLevel.SEPARATE, result.level());
        assertEquals(4, result.placement().occupiedRegionCount());
    }

    @Test
    void familyFoldsAFamilyEvenThoughThereIsRoom() {
        LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner(CompactMode.FAMILY).arrange(twoFamilies()));

        assertEquals(CompressionLevel.FAMILY, result.level());
        assertEquals(2, result.placement().occupiedRegionCount(),
                "one region per family, not one per item type");
    }

    @Test
    void allFoldsToTagGroupsEvenThoughThereIsRoom() {
        LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner(CompactMode.ALL).arrange(twoFamilies()));

        assertEquals(CompressionLevel.TAG_GROUP, result.level());
    }

    @Test
    void aModeThatFoldsStillStartsWhereItSaysWhenTheContainerIsFull() {
        // Ten item types into nine regions: separate cannot fit even at the start,
        // so every mode has to step down; only the starting level differs.
        List<ItemStackSpec> tenTypes = List.of(
                stack("iron_ingot", 64), stack("iron_block", 64),
                stack("gold_ingot", 64), stack("gold_block", 64),
                stack("copper_ingot", 64), stack("copper_block", 64),
                stack("zinc_ingot", 64), stack("zinc_block", 64),
                stack("tin_ingot", 64), stack("tin_block", 64));

        LayoutPlanner.Result.Layout auto = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner(CompactMode.AUTO).arrange(tenTypes));
        LayoutPlanner.Result.Layout family = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner(CompactMode.FAMILY).arrange(tenTypes));

        assertTrue(auto.placement().fits());
        assertTrue(family.placement().fits());
        assertEquals(CompressionLevel.FAMILY, auto.level(), "auto folds only because it must");
        assertEquals(CompressionLevel.FAMILY, family.level(), "family was already folding");
    }

    @Test
    void aFoldingModeNeverReportsAFittingContainerAsOverflow() {
        for (CompactMode mode : CompactMode.values()) {
            LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                    planner(mode).arrange(twoFamilies()));

            assertFalse(result.overflowed(), mode + " must not overflow a chest holding four types");
            assertTrue(result.placement().fits(), mode + " must place every group");
        }
    }

    @Test
    void foldingModesKeepTheFamilyOrderTheyWereGiven() {
        FamilyOrder ironFirst = new FamilyOrder(List.of(
                io.github.eykettle.bentosort.family.FamilyId.of("iron"),
                io.github.eykettle.bentosort.family.FamilyId.of("gold")));

        for (CompactMode mode : CompactMode.values()) {
            SlotTarget target = planner(mode, ironFirst).target(twoFamilies()).orElseThrow();

            assertEquals("iron", firstFamilyAt(target, 0), mode.toString());
            assertEquals("gold", firstFamilyAt(target, lastOccupiedCell(target)), mode.toString());
        }
    }

    @Test
    void anEmptyContainerStaysAtTheStartingLevelInEveryMode() {
        for (CompactMode mode : CompactMode.values()) {
            LayoutPlanner.Result.Layout result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                    planner(mode).arrange(List.of()));

            assertEquals(mode.startingLevel(), result.level());
            assertEquals(0, result.placement().occupiedRegionCount());
        }
    }

    @Test
    void aStripIsCutToTheModesTightnessToo() {
        LayoutPlanner planner = planner(CompactMode.FAMILY);

        SlotTarget target = planner.targetWithin(3, List.of(
                stack("iron_ingot", 64), stack("iron_block", 64))).orElseThrow();

        assertEquals(2, target.occupiedCellCount(),
                "folding two types of one family gives them two cells, not three regions");
        assertEquals("iron", firstFamilyAt(target, 0));
    }

    /** The family part of the registry path of the item in a cell. */
    private static String firstFamilyAt(SlotTarget target, int cell) {
        String path = target.itemAt(cell).orElseThrow().item().path();
        return path.substring(0, path.indexOf('_'));
    }

    private static int lastOccupiedCell(SlotTarget target) {
        for (int cell = target.cells().size() - 1; cell >= 0; cell--) {
            if (target.itemAt(cell).isPresent()) {
                return cell;
            }
        }
        throw new AssertionError("the layout is empty");
    }

    private static List<ItemStackSpec> twoFamilies() {
        return List.of(
                stack("iron_ingot", 64), stack("iron_block", 64),
                stack("gold_ingot", 64), stack("gold_block", 64));
    }

    private static LayoutPlanner planner(CompactMode mode) {
        return planner(mode, FamilyOrder.empty());
    }

    private static LayoutPlanner planner(CompactMode mode, FamilyOrder order) {
        return new LayoutPlanner(CHEST,
                FamilyResolverChain.defaultOrder(TAGS, TAG_PREFIXES, List.of()),
                order, TAGS, TAG_PREFIXES, RegionWidthPolicy.GREEDY, mode);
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
}
