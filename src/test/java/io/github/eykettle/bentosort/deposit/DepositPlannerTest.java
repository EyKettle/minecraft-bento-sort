package io.github.eykettle.bentosort.deposit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DepositPlannerTest {

    private static final StackKey IRON = StackKey.parse("minecraft:iron_ingot");
    private static final StackKey NUGGET = StackKey.parse("minecraft:iron_nugget");
    private static final StackKey GOLD = StackKey.parse("minecraft:gold_ingot");
    private static final StackKey EGG = StackKey.parse("minecraft:brown_egg");
    private static final StackKey PUMPKIN = StackKey.parse("minecraft:pumpkin");
    private static final ContainerShape CHEST = new ContainerShape(9, 3);
    private static final ContainerShape TWO_STRIPS = new ContainerShape(3, 2);

    @Test
    void twoStacksInAnEmptyChestShareItsFirstRegion() {
        var box = new Box(CHEST).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(0, 1), 128),
                DepositPlanner.plan(box, IRON, 128).orElseThrow());
        assertTrue(DepositPlanner.plan(box, IRON, 0).isEmpty());
    }

    @Test
    void anEmptyCellInAnotherGroupsRegionIsNotRoom() {
        var box = new Box(CHEST).put(0, GOLD, 64).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(9), 64),
                DepositPlanner.plan(box, IRON, 64).orElseThrow());
    }

    @Test
    void smallStacksDoNotBorrowThePumpkinsRegion() {
        var box = new Box(new ContainerShape(3, 5))
                .put(0, StackKey.parse("minecraft:apple"), 64)
                .put(3, EGG, 16).put(6, PUMPKIN, 63).storage(EGG);

        assertEquals(new DepositPlanner.Deposit(List.of(4), 5),
                DepositPlanner.plan(box, EGG, 5).orElseThrow());
    }

    @Test
    void familyRoomIsFoundWhereItActuallySits() {
        var box = new Box(new ContainerShape(3, 4)).compact(CompactMode.FAMILY)
                .put(0, StackKey.parse("minecraft:gold_block"), 1).put(3, GOLD, 1)
                .put(6, StackKey.parse("minecraft:iron_block"), 1).put(9, IRON, 1)
                .storage(NUGGET);

        assertEquals(new DepositPlanner.Deposit(List.of(7), 1),
                DepositPlanner.plan(box, NUGGET, 1).orElseThrow());
    }

    @Test
    void aRefillTakesPrecedenceOverAnEarlierSameGroupVacancy() {
        var box = new Box(CHEST).put(0, IRON, 64).put(9, IRON, 63).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(9, 1), 2),
                DepositPlanner.plan(box, IRON, 2).orElseThrow());
    }

    @Test
    void aRefillUsesTheExistingRegionEvenWhenSortingWouldMoveIt() {
        var box = new Box(new ContainerShape(3, 3))
                .put(0, GOLD, 64).put(3, PUMPKIN, 1).put(6, IRON, 63).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(6), 1),
                DepositPlanner.plan(box, IRON, 1).orElseThrow());
    }

    @Test
    void arrivalDoesNotCompressAGridThatAlreadyFits() {
        var box = new Box(TWO_STRIPS).put(0, GOLD, 1).put(3, IRON, 1).storage(NUGGET);

        assertTrue(DepositPlanner.plan(box, NUGGET, 1).isEmpty());
    }

    @Test
    void alreadyNecessaryCompressionCanShareAnActualFamilyRegion() {
        var box = new Box(TWO_STRIPS).put(0, GOLD, 1).put(3, IRON, 1)
                .put(4, NUGGET, 1).storage(StackKey.parse("minecraft:iron_block"));
        var block = StackKey.parse("minecraft:iron_block");

        assertEquals(new DepositPlanner.Deposit(List.of(5), 1),
                DepositPlanner.plan(box, block, 1).orElseThrow());
    }

    @Test
    void aMixedRegionIsNotARefillDestination() {
        var box = new Box(TWO_STRIPS).put(0, IRON, 63).put(1, GOLD, 1).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(3), 1),
                DepositPlanner.plan(box, IRON, 1).orElseThrow());
    }

    @Test
    void aFrozenOccupantKeepsTheRegionFromBeingClaimedAsEmpty() {
        var box = new Box(TWO_STRIPS).put(0, GOLD, 1).freeze(0).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(3), 1),
                DepositPlanner.plan(box, IRON, 1).orElseThrow());
    }

    @Test
    void aFrozenRefillIsNotAvailableEvenWhenItHoldsTheIncomingItem() {
        var box = new Box(TWO_STRIPS).put(0, IRON, 63).freeze(0).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(1), 1),
                DepositPlanner.plan(box, IRON, 1).orElseThrow());
    }

    @Test
    void extensionPrefersTheColumnsWhereTheGroupAlreadySits() {
        var box = new Box(CHEST).put(6, IRON, 64).put(7, IRON, 64)
                .put(8, IRON, 64).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(15), 1),
                DepositPlanner.plan(box, IRON, 1).orElseThrow());
    }

    @Test
    void realSlotCapacityDeterminesHowMuchCanMove() {
        var box = new Box(TWO_STRIPS).put(0, GOLD, 64).put(3, IRON, 63)
                .deny(4).deny(5).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(3), 1),
                DepositPlanner.plan(box, IRON, 2).orElseThrow());
    }

    @Test
    void theConfiguredCutControlsWhichCellsShareARegion() {
        var box = new Box(new ContainerShape(7, 2)).width(RegionWidthPolicy.EVEN)
                .put(3, GOLD, 64).put(5, IRON, 64).storage(IRON);

        assertEquals(new DepositPlanner.Deposit(List.of(6), 1),
                DepositPlanner.plan(box, IRON, 1).orElseThrow());
    }

    private static final class Box {

        private final ContainerShape shape;
        private final List<SlotState> cells;
        private final List<Integer> denied = new ArrayList<>();
        private FrozenCells frozen = FrozenCells.none();
        private LayoutConfig config = LayoutConfig.defaults();

        private Box(ContainerShape shape) {
            this.shape = shape;
            cells = new ArrayList<>(Collections.nCopies(shape.cellCount(), SlotState.EMPTY));
        }

        private Box put(int cell, StackKey key, int count) {
            cells.set(cell, new SlotState(key, count));
            return this;
        }

        private Box compact(CompactMode mode) {
            config = config.withCompact(mode);
            return this;
        }

        private Box width(RegionWidthPolicy policy) {
            config = config.withWidthPolicy(policy);
            return this;
        }

        private Box freeze(int index) {
            frozen = FrozenCells.at(List.of(index));
            return this;
        }

        private Box deny(int index) {
            denied.add(index);
            return this;
        }

        private DepositPlanner.Storage storage(StackKey incoming) {
            var limits = new HashMap<StackKey, Integer>();
            var room = new ArrayList<Integer>();
            for (int cell = 0; cell < cells.size(); cell++) {
                SlotState state = cells.get(cell);
                if (state.isOccupied()) {
                    limits.put(state.item(), limit(state.item()));
                }
                room.add(!denied.contains(cell) && (!state.isOccupied() || incoming.equals(state.item()))
                        ? limit(incoming) - state.count() : 0);
            }
            LayoutSettings settings = config.toSettings(item -> Set.of(), ItemGroups.NONE);
            return new DepositPlanner.Storage(shape, settings, frozen, cells, limits, room);
        }

        private static int limit(StackKey key) {
            return EGG.equals(key) ? 16 : 64;
        }
    }
}
