package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import java.util.List;
import org.junit.jupiter.api.Test;

class SlotTargetTest {

    private static final RegionLayout CHEST = RegionLayout.of(new ContainerShape(9, 3));

    @Test
    void stacksFillTheFirstRegionLeftToRight() {
        SlotTarget target = targetOf(List.of(group("iron", stack("iron_ingot", 192, 64))));

        assertEquals(StackKey.parse("minecraft:iron_ingot"), target.itemAt(0).orElseThrow());
        assertEquals(64, target.at(0).count());
        assertEquals(64, target.at(1).count());
        assertEquals(64, target.at(2).count());
        assertFalse(target.at(3).isOccupied());
    }

    @Test
    void aQuantityPastTheFirstRegionContinuesInTheRegionBelow() {
        SlotTarget target = targetOf(List.of(group("iron", stack("iron_ingot", 260, 64))));

        assertEquals(64, target.at(2).count());
        assertFalse(target.at(3).isOccupied());
        assertEquals(StackKey.parse("minecraft:iron_ingot"), target.itemAt(9).orElseThrow());
        assertEquals(64, target.at(9).count());
        assertEquals(4, target.at(10).count());
    }

    @Test
    void anItemEndingMidRegionLeavesTheRestOfThatRegionBlank() {
        SlotTarget target = targetOf(List.of(group("iron", stack("iron_ingot", 66, 64))));

        assertEquals(2, target.occupiedCellCount());
        assertEquals(64, target.at(0).count());
        assertEquals(2, target.at(1).count());
        assertEquals(SlotTarget.SlotState.EMPTY, target.at(2));
        assertFalse(target.at(9).isOccupied());
    }

    @Test
    void threeFamiliesFillASquareInTheFirstColumn() {
        SlotTarget target = targetOf(List.of(
                group("iron", stack("iron_ingot", 64, 64)),
                group("gold", stack("gold_ingot", 64, 64)),
                group("copper", stack("copper_ingot", 64, 64))));

        assertEquals(java.util.Set.of("minecraft:iron_ingot", "minecraft:gold_ingot",
                        "minecraft:copper_ingot"),
                java.util.Set.of(
                        target.itemAt(0).orElseThrow().toString(),
                        target.itemAt(9).orElseThrow().toString(),
                        target.itemAt(18).orElseThrow().toString()));
        assertEquals(3, target.occupiedCellCount());
    }

    @Test
    void aFoldedFamilySharesOneRegion() {
        SlotTarget target = targetOf(List.of(group("iron",
                stack("iron_block", 1, 64),
                stack("iron_ingot", 1, 64),
                stack("iron_nugget", 1, 64))));

        assertEquals(java.util.Set.of("iron_block", "iron_ingot", "iron_nugget"),
                java.util.Set.of(
                        target.itemAt(0).orElseThrow().item().path(),
                        target.itemAt(1).orElseThrow().item().path(),
                        target.itemAt(2).orElseThrow().item().path()));
        assertEquals(3, target.occupiedCellCount());
        assertFalse(target.at(9).isOccupied());
    }

    @Test
    void aFourthGroupStartsTheSecondColumnRatherThanTheNextRow() {
        SlotTarget target = targetOf(List.of(
                group("a", stack("a_item", 64, 64)),
                group("b", stack("b_item", 64, 64)),
                group("c", stack("c_item", 64, 64)),
                group("d", stack("d_item", 64, 64))));

        assertEquals("c_item", target.itemAt(18).orElseThrow().item().path());
        assertEquals("d_item", target.itemAt(3).orElseThrow().item().path());
        assertEquals("d_item", target.at(3, 0).item().item().path());
    }

    @Test
    void aSingleRowContainerPacksAlongTheRow() {
        RegionLayout row = RegionLayout.of(new ContainerShape(9, 1));
        SlotTarget target = SlotTarget.from(Placement.place(row, List.of(
                group("a", stack("a_item", 64, 64)),
                group("b", stack("b_item", 64, 64)))));

        assertEquals("a_item", target.itemAt(0).orElseThrow().item().path());
        assertEquals("b_item", target.itemAt(1).orElseThrow().item().path());
    }

    @Test
    void emptyCellsAreAirAndHoldNoCount() {
        SlotTarget target = targetOf(List.of(group("a", stack("a_item", 64, 64))));

        assertTrue(target.itemAt(26).isEmpty());
        assertEquals(0, target.at(26).count());
        assertEquals(SlotTarget.SlotState.EMPTY, target.at(26));
    }

    @Test
    void theTargetKeepsTheShapesDimensions() {
        SlotTarget target = targetOf(List.of(group("a", stack("a_item", 64, 64))));

        assertEquals(9, target.width());
        assertEquals(3, target.height());
        assertEquals(27, target.cells().size());
    }

    private static SlotTarget targetOf(List<StackGroup> groups) {
        return SlotTarget.from(Placement.place(CHEST, groups));
    }

    private static StackGroup group(String key, ItemStackSpec... items) {
        return new StackGroup(key, FamilyId.of(key), List.of(items));
    }

    private static ItemStackSpec stack(String path, int count, int maxStackSize) {
        return ItemStackSpec.of(ItemId.parse("minecraft:" + path), count, maxStackSize);
    }
}
