package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.click.CursorInventory;
import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMembership;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.plan.FrozenCells;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.deposit.DepositMode;

/**
 * The decision a sort produces has to be read back by the caller as four
 * different answers. Telling a full box from an arranged box from a tight box
 * is the whole point of deciding before clicking: a player who presses sort
 * and gets nothing at all cannot tell a bug from a box that needed nothing.
 */
class SortDecisionTest {

    private static final ToIntFunction<StackKey> SIXTY_FOUR = key -> 64;
    private static final ContainerShape CHEST = new ContainerShape(9, 3);

    private static LayoutSettings settings() {
        return new LayoutSettings(
                FamilyResolverChain.defaultOrder(item -> Set.of(), List.of(),
                        List.of(new FamilyMembership(ItemId.parse("minecraft:iron_ingot"),
                                FamilyId.of("iron")),
                                new FamilyMembership(ItemId.parse("minecraft:gold_ingot"),
                                        FamilyId.of("gold")),
                                new FamilyMembership(ItemId.parse("minecraft:coal"),
                                        FamilyId.of("coal")))),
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

    private static List<SlotTarget.SlotState> emptyChest() {
        List<SlotTarget.SlotState> cells = new ArrayList<>(27);
        for (int i = 0; i < 27; i++) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        return cells;
    }

    private static SlotTarget.SlotState stack(String item, int count) {
        return new SlotTarget.SlotState(StackKey.parse(item), count);
    }

    @Test
    @DisplayName("a container already in its layout needs no clicks")
    void anArrangedContainerIsReportedArranged() {
        List<SlotTarget.SlotState> cells = emptyChest();
        // Iron in the first region, gold in the second, nothing else.
        cells.set(0, stack("minecraft:iron_ingot", 64));
        cells.set(1, stack("minecraft:iron_ingot", 32));

        SortDecision decision =
                SortDecision.wholeContainer(cells, CHEST, settings(), SIXTY_FOUR, FrozenCells.none());

        assertInstanceOf(SortDecision.AlreadyArranged.class, decision);
    }

    @Test
    void sortingVariantsAcrossColumnsIsStableOnTheNextPress() {
        var cells = emptyChest();
        var pickaxe = ItemId.parse("minecraft:diamond_pickaxe");
        for (int cell = 0; cell < 4; cell++) {
            var variant = new StackKey(pickaxe, "damage=" + (4 - cell));
            cells.set(cell, new SlotTarget.SlotState(variant, 1));
        }
        var first = assertInstanceOf(SortDecision.Clicks.class,
                SortDecision.wholeContainer(cells, CHEST, settings(), key -> 1, FrozenCells.none()));
        var replay = CursorInventory.holding(cells, key -> 1);
        replay.applyAll(first.clicks());

        assertEquals(cells.subList(0, 4),
                List.of(replay.at(0), replay.at(9), replay.at(18), replay.at(3)));
        assertInstanceOf(SortDecision.AlreadyArranged.class, SortDecision.wholeContainer(
                replay.cells(), CHEST, settings(), key -> 1, FrozenCells.none()));
    }

    @Test
    @DisplayName("a container that cannot hold its contents says how many regions it wants")
    void aFullContainerReportsTheRegionCount() {
        List<SlotTarget.SlotState> cells = emptyChest();
        // A chest has nine regions. Twelve different items, each one of its own
        // family, must need at least twelve regions at the loosest level that has
        // no tags to fold by.
        List<String> items = List.of(
                "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:coal",
                "minecraft:diamond", "minecraft:emerald", "minecraft:redstone",
                "minecraft:lapis_lazuli", "minecraft:quartz", "minecraft:flint",
                "minecraft:clay_ball", "minecraft:brick", "minecraft:sugar");
        for (int i = 0; i < items.size(); i++) {
            cells.set(i, stack(items.get(i), 64));
        }

        SortDecision decision =
                SortDecision.wholeContainer(cells, CHEST, settings(), SIXTY_FOUR, FrozenCells.none());

        SortDecision.DoesNotFit doesNotFit =
                assertInstanceOf(SortDecision.DoesNotFit.class, decision);
        assertEquals(9, doesNotFit.available());
        assertTrue(doesNotFit.needed() > 9,
                "twelve item types cannot fit nine regions, got " + doesNotFit.needed());
    }

    @Test
    @DisplayName("a shuffled container comes back with the clicks that fix it")
    void aShuffledContainerGetsClicks() {
        List<SlotTarget.SlotState> cells = emptyChest();
        // Iron in cell 0 and gold in cell 1, both in the first region: the gold
        // belongs in the second region, so a click has to move it.
        cells.set(0, stack("minecraft:iron_ingot", 64));
        cells.set(1, stack("minecraft:gold_ingot", 64));

        SortDecision decision =
                SortDecision.wholeContainer(cells, CHEST, settings(), SIXTY_FOUR, FrozenCells.none());

        SortDecision.Clicks clicks = assertInstanceOf(SortDecision.Clicks.class, decision);
        assertTrue(clicks.clicks().size() >= 3, "a swap needs at least three clicks");
    }

    @Test
    @DisplayName("sorting one strip moves only the cells inside it")
    void aStripSortStaysInsideTheStrip() {
        List<SlotTarget.SlotState> cells = emptyChest();
        RegionLayout layout = RegionLayout.of(CHEST);
        var firstRegion = layout.region(0);
        // Two part stacks of one item with a gap between them: within the strip
        // they belong adjacent, and the click that does it must stay inside.
        cells.set(firstRegion.cellIndices().get(0), stack("minecraft:iron_ingot", 20));
        cells.set(firstRegion.cellIndices().get(2), stack("minecraft:iron_ingot", 20));

        SortDecision decision =
                SortDecision.singleRegion(cells, firstRegion.cellIndices(), settings(), SIXTY_FOUR);

        SortDecision.Clicks clicks = assertInstanceOf(SortDecision.Clicks.class, decision);
        for (var click : clicks.clicks()) {
            assertTrue(click.cell() >= 0 && click.cell() < firstRegion.cellCount(),
                    "a strip sort clicks only cells of the strip, saw " + click.cell());
        }
    }

    @Test
    @DisplayName("a strip of three different items is already in the order a strip sorts to")
    void threeDifferentItemsAreAlreadyOrdered() {
        List<SlotTarget.SlotState> cells = emptyChest();
        RegionLayout layout = RegionLayout.of(CHEST);
        var firstRegion = layout.region(0);
        // A strip's contents pack along it, one kind per cell, in the order the
        // layout names them. Three kinds in three cells is that layout already, so
        // the answer is that there is nothing to do -- not that the strip is stuck.
        cells.set(firstRegion.cellIndices().get(0), stack("minecraft:coal", 64));
        cells.set(firstRegion.cellIndices().get(1), stack("minecraft:diamond", 64));
        cells.set(firstRegion.cellIndices().get(2), stack("minecraft:emerald", 64));

        SortDecision decision =
                SortDecision.singleRegion(cells, firstRegion.cellIndices(), settings(), SIXTY_FOUR);

        assertInstanceOf(SortDecision.AlreadyArranged.class, decision);
    }

    @Test
    @DisplayName("a strip's contents never ask for more cells than the strip has")
    void aStripAlwaysFitsWhatItHolds() {
        // Reading N cells out and laying them back into N cells cannot need more
        // than N: each cell holds at most one stack's worth of one item, so a kind
        // spread over c cells totals at most c stacks, which is c cells of demand.
        // Walk the sizes to make sure the decision agrees rather than reporting a
        // strip too small for what it already holds.
        for (int cellCount = 1; cellCount <= 5; cellCount++) {
            ContainerShape strip = new ContainerShape(cellCount, 1);
            RegionLayout layout = RegionLayout.of(strip);
            var only = layout.region(0);
            List<SlotTarget.SlotState> cells = new ArrayList<>(cellCount);
            for (int i = 0; i < cellCount; i++) {
                cells.add(SlotTarget.SlotState.EMPTY);
            }
            for (int i = 0; i < cellCount; i++) {
                cells.set(i, stack("minecraft:coal", 64));
            }

            SortDecision decision =
                    SortDecision.singleRegion(cells, only.cellIndices(), settings(), SIXTY_FOUR);

            assertInstanceOf(SortDecision.AlreadyArranged.class, decision,
                    cellCount + " full cells of one item are already arranged");
        }
    }

    @Test
    @DisplayName("a strip already holding its own layout is reported arranged")
    void anArrangedStripIsReportedArranged() {
        List<SlotTarget.SlotState> cells = emptyChest();
        RegionLayout layout = RegionLayout.of(CHEST);
        var firstRegion = layout.region(0);
        cells.set(firstRegion.cellIndices().get(0), stack("minecraft:coal", 64));

        SortDecision decision =
                SortDecision.singleRegion(cells, firstRegion.cellIndices(), settings(), SIXTY_FOUR);

        assertInstanceOf(SortDecision.AlreadyArranged.class, decision);
    }

    @Test
    @DisplayName("an empty container is already arranged")
    void anEmptyContainerIsArranged() {
        SortDecision decision =
                SortDecision.wholeContainer(emptyChest(), CHEST, settings(), SIXTY_FOUR,
                        FrozenCells.none());

        assertInstanceOf(SortDecision.AlreadyArranged.class, decision);
    }

    @Test
    @DisplayName("two half stacks of one item in one region become one full stack")
    void aSplitStackIsMerged() {
        List<SlotTarget.SlotState> cells = emptyChest();
        cells.set(0, stack("minecraft:iron_ingot", 32));
        cells.set(1, stack("minecraft:iron_ingot", 32));

        SortDecision decision =
                SortDecision.wholeContainer(cells, CHEST, settings(), SIXTY_FOUR, FrozenCells.none());

        SortDecision.Clicks clicks = assertInstanceOf(SortDecision.Clicks.class, decision);
        // Pick one up, merge it into the other: two clicks.
        assertEquals(2, clicks.clicks().size());
    }
}
