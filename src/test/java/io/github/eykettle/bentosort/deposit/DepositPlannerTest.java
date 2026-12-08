package io.github.eykettle.bentosort.deposit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/**
 * Where one deposit belongs.
 *
 * <p>These tests pin the rule that a deposit lands where a sort would put it: the
 * container is laid out as if the stack were already in it, and the cells that layout
 * gives the stack are the cells to fill. A deposit planned any other way would need a
 * sort afterwards to reach the same place.
 */
class DepositPlannerTest {

    private static final ToIntFunction<StackKey> SIXTY_FOUR = stack -> 64;
    private static final StackKey IRON = StackKey.of(ItemId.parse("minecraft:iron_ingot"));
    private static final StackKey GOLD = StackKey.of(ItemId.parse("minecraft:gold_ingot"));
    private static final ContainerShape CHEST = new ContainerShape(9, 3);

    private static List<SlotTarget.SlotState> chest() {
        List<SlotTarget.SlotState> cells = new ArrayList<>(27);
        for (int cell = 0; cell < 27; cell++) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        return cells;
    }

    @Test
    void anEmptyChestTakesTheStackInTheFirstCellOfTheFirstStrip() {
        List<Integer> room = DepositPlanner.cellsFor(chest(), CHEST,
                LayoutSettings.defaults(), IRON, 64, SIXTY_FOUR, FrozenCells.none()).orElseThrow();

        assertEquals(List.of(0), room,
                "a full stack needs one cell, and the layout gives it the first cell of "
                        + "the first strip: " + room);
    }

    @Test
    void aDepositThatNeedsTwoCellsGetsTwoCellsOfTheSameStrip() {
        List<Integer> room = DepositPlanner.cellsFor(chest(), CHEST,
                LayoutSettings.defaults(), IRON, 128, SIXTY_FOUR, FrozenCells.none()).orElseThrow();

        assertEquals(List.of(0, 1), room,
                "two stacks of one item share one strip, side by side across its row: " + room);
    }

    @Test
    void aDepositSkipsACellAnotherItemHolds() {
        List<SlotTarget.SlotState> cells = chest();
        cells.set(0, new SlotTarget.SlotState(GOLD, 64));

        List<Integer> room = DepositPlanner.cellsFor(cells, CHEST,
                LayoutSettings.defaults(), IRON, 64, SIXTY_FOUR, FrozenCells.none()).orElseThrow();

        assertTrue(!room.contains(0), "gold sits there, so iron cannot: " + room);
        assertTrue(room.contains(9), "the rest of the strip is still free: " + room);
    }

    @Test
    void aStackTopsUpACellThatAlreadyHoldsIt() {
        List<SlotTarget.SlotState> cells = chest();
        cells.set(0, new SlotTarget.SlotState(IRON, 20));

        List<Integer> room = DepositPlanner.cellsFor(cells, CHEST,
                LayoutSettings.defaults(), IRON, 64, SIXTY_FOUR, FrozenCells.none()).orElseThrow();

        assertEquals(0, room.getFirst(),
                "topping up the cell it already occupies comes before an empty one: " + room);
    }

    @Test
    void aFullCellOfTheSameStackIsNotOffered() {
        List<SlotTarget.SlotState> cells = chest();
        cells.set(0, new SlotTarget.SlotState(IRON, 64));

        List<Integer> room = DepositPlanner.cellsFor(cells, CHEST,
                LayoutSettings.defaults(), IRON, 64, SIXTY_FOUR, FrozenCells.none()).orElseThrow();

        assertTrue(!room.contains(0), "a full cell takes nothing: " + room);
    }

    @Test
    void aDepositWithNowhereToLandSaysSo() {
        List<SlotTarget.SlotState> cells = chest();
        for (int cell = 0; cell < 27; cell++) {
            cells.set(cell, new SlotTarget.SlotState(GOLD, 64));
        }

        assertTrue(DepositPlanner.cellsFor(cells, CHEST, LayoutSettings.defaults(),
                IRON, 64, SIXTY_FOUR, FrozenCells.none()).isEmpty(),
                "every cell holds another item, so there is no answer to give");
    }

    @Test
    void oneItemCanFillTheLastSpaceInAnExistingStack() {
        ContainerShape shape = new ContainerShape(1, 1);
        List<SlotTarget.SlotState> cells = List.of(new SlotTarget.SlotState(IRON, 63));

        List<Integer> room = DepositPlanner.cellsFor(cells, shape, LayoutSettings.defaults(),
                IRON, 1, SIXTY_FOUR, FrozenCells.none()).orElseThrow();

        assertEquals(List.of(0), room);
    }

    @Test
    void oneItemKeepsTheOtherKindsRegionFreeOfIt() {
        List<SlotTarget.SlotState> cells = chest();
        cells.set(0, new SlotTarget.SlotState(GOLD, 64));
        cells.set(9, new SlotTarget.SlotState(IRON, 64));

        List<Integer> room = DepositPlanner.cellsFor(cells, CHEST, LayoutSettings.defaults(),
                IRON, 1, SIXTY_FOUR, FrozenCells.none()).orElseThrow();

        assertEquals(List.of(10), room);
    }

    @Test
    void oneMoreItemCannotEnterAFullStackWithoutAnExtraCell() {
        ContainerShape shape = new ContainerShape(1, 1);
        List<SlotTarget.SlotState> cells = List.of(new SlotTarget.SlotState(IRON, 64));

        assertTrue(DepositPlanner.cellsFor(cells, shape, LayoutSettings.defaults(),
                IRON, 1, SIXTY_FOUR, FrozenCells.none()).isEmpty());
    }

    @Test
    void anEmptyStackIsNotADeposit() {
        assertTrue(DepositPlanner.cellsFor(chest(), CHEST, LayoutSettings.defaults(),
                IRON, 0, SIXTY_FOUR, FrozenCells.none()).isEmpty());
    }

    @Test
    void aDepositNeverLandsOnACellTheGuardKeeps() {
        // A frozen cell holds the same item the deposit is, which is the one case where
        // its read-back target looks like a cell the layout gave this stack. Filling it
        // would be the swap the guard exists to stop.
        List<SlotTarget.SlotState> cells = chest();
        cells.set(4, new SlotTarget.SlotState(IRON, 1));

        List<Integer> room = DepositPlanner.cellsFor(cells, CHEST, LayoutSettings.defaults(),
                IRON, 64, SIXTY_FOUR, FrozenCells.at(List.of(4))).orElseThrow();

        assertTrue(!room.contains(4), "the guard keeps this cell, so no deposit enters it: " + room);
    }

    @Test
    void aDepositLandsWhereTheSameSortWouldPutIt() {
        // The rule, stated as a comparison rather than as a case: whatever cells the
        // planner offers, sorting the container afterwards must leave the stack there.
        List<SlotTarget.SlotState> cells = chest();
        cells.set(0, new SlotTarget.SlotState(GOLD, 64));
        cells.set(9, new SlotTarget.SlotState(IRON, 32));

        List<Integer> room = DepositPlanner.cellsFor(cells, CHEST,
                LayoutSettings.defaults(), IRON, 32, SIXTY_FOUR, FrozenCells.none()).orElseThrow();

        assertTrue(room.stream().allMatch(cell -> cells.get(cell).item() == null
                        || cells.get(cell).item().equals(IRON)),
                "every offered cell either is empty or already holds this stack: " + room);
    }
}
