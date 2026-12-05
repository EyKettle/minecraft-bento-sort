package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlacementTest {

    private static final RegionLayout CHEST = RegionLayout.of(new ContainerShape(9, 3));

    @Test
    void anItemTakingOneRegionLeavesTheNextEmpty() {
        StackGroup iron = group("iron", stack("iron_ingot", 64, 64));

        Placement placement = Placement.place(CHEST, List.of(iron));

        assertTrue(placement.fits());
        assertEquals(1, placement.occupiedRegionCount());
        assertTrue(placement.contents().get(1).isEmpty());
    }

    @Test
    void aQuantityBeyondOneRegionTakesTheNextRegionDownTheSameColumn() {
        StackGroup iron = group("iron", stack("iron_ingot", 200, 64));

        Placement placement = Placement.place(CHEST, List.of(iron));

        assertEquals(3, placement.contents().get(0).fills().size());
        assertEquals(1, placement.contents().get(1).fills().size());
        assertEquals(64, placement.contents().get(0).fills().get(0).count());
        assertEquals(8, placement.contents().get(1).fills().getFirst().count());
        assertEquals(9, placement.contents().get(1).filledCellIndices().getFirst());
    }

    @Test
    void stacksOfOneGroupShareARegionWhenTheyFit() {
        StackGroup iron = group("iron",
                stack("iron_block", 64, 64),
                stack("iron_ingot", 64, 64),
                stack("iron_nugget", 64, 64));

        Placement placement = Placement.place(CHEST, List.of(iron));

        assertEquals(3, placement.contents().get(0).fills().size());
        assertEquals(1, placement.occupiedRegionCount());
    }

    @Test
    void aGroupPastTheLastRegionIsReportedUnplaced() {
        StackGroup big = group("big", stack("cobblestone", 64 * 40, 64));

        Placement placement = Placement.place(CHEST, List.of(big));

        assertFalse(placement.fits());
        assertEquals(List.of("big"), placement.unplacedGroups());
    }

    @Test
    void aGroupFillingExactlyEveryRegionStillFits() {
        StackGroup big = group("big", stack("cobblestone", 64 * 27, 64));

        Placement placement = Placement.place(CHEST, List.of(big));

        assertTrue(placement.fits());
        assertEquals(9, placement.occupiedRegionCount());
    }

    @Test
    void groupsArePlacedInOrderTakingWholeRegions() {
        StackGroup first = group("a", stack("a_item", 64, 64));
        StackGroup second = group("b", stack("b_item", 64, 64));

        Placement placement = Placement.place(CHEST, List.of(first, second));

        assertEquals(ItemId.parse("minecraft:a_item"),
                placement.contents().get(0).fills().getFirst().item().item());
        assertEquals(ItemId.parse("minecraft:b_item"),
                placement.contents().get(1).fills().getFirst().item().item());
    }

    @Test
    void theThirdRegionOfAColumnStartsTheSquare() {
        Placement placement = Placement.place(CHEST, List.of(
                group("a", stack("a_item", 64, 64)),
                group("b", stack("b_item", 64, 64)),
                group("c", stack("c_item", 64, 64))));

        List<Integer> cells = List.of(
                placement.contents().get(0).filledCellIndices().getFirst(),
                placement.contents().get(1).filledCellIndices().getFirst(),
                placement.contents().get(2).filledCellIndices().getFirst());
        assertEquals(List.of(0, 9, 18), cells);
    }

    @Test
    void theFourthGroupStartsTheSecondColumn() {
        Placement placement = Placement.place(CHEST, List.of(
                group("a", stack("a_item", 64, 64)),
                group("b", stack("b_item", 64, 64)),
                group("c", stack("c_item", 64, 64)),
                group("d", stack("d_item", 64, 64))));

        assertEquals(3, placement.contents().get(3).filledCellIndices().getFirst());
    }

    @Test
    void aRegionNeverMixesTwoGroups() {
        StackGroup a = group("a", stack("a_item", 64, 64), stack("a2_item", 64, 64));
        StackGroup b = group("b", stack("b_item", 64, 64));

        Placement placement = Placement.place(CHEST, List.of(a, b));

        assertEquals(2, placement.contents().get(0).fills().size());
        assertEquals(1, placement.contents().get(1).fills().size());
        assertTrue(placement.contents().get(0).fills().stream()
                .allMatch(fill -> fill.item().item().path().startsWith("a")));
    }

    @Test
    void anEmptyLayoutPlacesNothingAndReportsEverythingUnplaced() {
        RegionLayout tiny = RegionLayout.of(new ContainerShape(1, 1));
        StackGroup a = group("a", stack("a_item", 64, 64));
        StackGroup b = group("b", stack("b_item", 64, 64));

        Placement placement = Placement.place(tiny, List.of(a, b));

        assertFalse(placement.fits());
        assertEquals(List.of("b"), placement.unplacedGroups());
    }

    private static StackGroup group(String key, ItemStackSpec... items) {
        return new StackGroup(key, FamilyId.of(key), List.of(items));
    }

    private static ItemStackSpec stack(String path, int count, int maxStackSize) {
        return new ItemStackSpec(ItemId.parse("minecraft:" + path), count, maxStackSize);
    }
}
