package io.github.eykettle.bentosort.click;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.SlotTarget;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClickPlannerTest {

    private static final StackKey IRON = StackKey.parse("minecraft:iron_ingot");
    private static final StackKey GOLD = StackKey.parse("minecraft:gold_ingot");
    private static final StackKey COAL = StackKey.parse("minecraft:coal");

    private static final ToIntFunction<StackKey> SIXTY_FOUR = item -> 64;

    private static SlotTarget.SlotState filled(StackKey item, int count) {
        return new SlotTarget.SlotState(item, count);
    }

    private static SlotTarget target(SlotTarget.SlotState... cells) {
        List<SlotTarget.SlotState> states = new ArrayList<>(List.of(cells));
        return SlotTarget.of(1, states);
    }

    /** Runs a plan over a copy of the container and reports whether it lands. */
    private static boolean replayReaches(CursorInventory start, SlotTarget target) {
        CursorInventory walk = CursorInventory.holding(start.cells(), SIXTY_FOUR);
        List<Click> plan = new ClickPlanner(SIXTY_FOUR).plan(walk, target);
        for (Click click : plan) {
            walk.apply(click);
        }
        return walk.matches(target);
    }

    @Test
    @DisplayName("a container already at the target costs no clicks")
    void settledContainerNeedsNoClicks() {
        CursorInventory current = CursorInventory.holding(
                List.of(filled(IRON, 10), filled(GOLD, 4)), SIXTY_FOUR);
        SlotTarget target = target(filled(IRON, 10), filled(GOLD, 4));

        assertTrue(new ClickPlanner(SIXTY_FOUR).plan(current, target).isEmpty());
    }

    @Test
    @DisplayName("swapping two stacks takes three clicks and lands on the target")
    void swappingTwoStacks() {
        CursorInventory current = CursorInventory.holding(
                List.of(filled(GOLD, 4), filled(IRON, 10)), SIXTY_FOUR);
        SlotTarget target = target(filled(IRON, 10), filled(GOLD, 4));

        List<Click> plan = new ClickPlanner(SIXTY_FOUR).plan(current, target);

        assertEquals(3, plan.size());
        assertTrue(replayReaches(current, target));
    }

    @Test
    @DisplayName("a plan that runs replays onto the target, whatever the start")
    void everyPlanReplaysOntoItsTarget() {
        // Every arrangement of three distinct stacks over three cells.
        List<SlotTarget.SlotState> states = List.of(
                filled(IRON, 5), filled(GOLD, 7), filled(COAL, 3));
        List<List<Integer>> orders = permutations(List.of(0, 1, 2));
        for (List<Integer> order : orders) {
            List<SlotTarget.SlotState> arrangement = new ArrayList<>();
            for (int index : order) {
                arrangement.add(states.get(index));
            }
            SlotTarget target = SlotTarget.of(1, states);
            CursorInventory current = CursorInventory.holding(arrangement, SIXTY_FOUR);

            assertTrue(replayReaches(current, target),
                    "no plan reached the target from " + arrangement);
        }
    }

    @Test
    @DisplayName("a stack split across two cells ends up merged where the target wants it")
    void mergingTwoPartialStacks() {
        CursorInventory current = CursorInventory.holding(
                List.of(filled(IRON, 30), filled(IRON, 20)), SIXTY_FOUR);
        SlotTarget target = target(filled(IRON, 50), SlotTarget.SlotState.EMPTY);

        List<Click> plan = new ClickPlanner(SIXTY_FOUR).plan(current, target);

        assertFalse(plan.isEmpty());
        assertTrue(replayReaches(current, target));
    }

    @Test
    @DisplayName("a merge that overflows the stack leaves the remainder in the next cell")
    void mergeOverflowStaysInTheContainer() {
        CursorInventory current = CursorInventory.holding(
                List.of(filled(IRON, 50), filled(IRON, 30)), SIXTY_FOUR);
        SlotTarget target = target(filled(IRON, 64), filled(IRON, 16));

        assertTrue(replayReaches(current, target));
    }

    @Test
    void aPartialStackBeforeFullStacksIsLeftAloneWhenOtherItemsMove() {
        var current = CursorInventory.holding(List.of(filled(IRON, 1), filled(IRON, 64),
                filled(IRON, 64), filled(GOLD, 1), filled(COAL, 1)), SIXTY_FOUR);
        var target = target(filled(IRON, 1), filled(IRON, 64), filled(IRON, 64),
                filled(COAL, 1), filled(GOLD, 1));

        List<Click> clicks = new ClickPlanner(SIXTY_FOUR).plan(current, target);

        assertEquals(3, clicks.size());
        assertTrue(clicks.stream().allMatch(click -> click.cell() >= 3));
        current.applyAll(clicks);
        assertTrue(current.matches(target));
    }

    @Test
    @DisplayName("an item the target does not hold at all makes the plan empty")
    void aContainerThatChangedUnderThePlanGetsNoPlan() {
        CursorInventory current = CursorInventory.holding(
                List.of(filled(IRON, 10), filled(GOLD, 4)), SIXTY_FOUR);
        SlotTarget target = target(filled(IRON, 10), filled(COAL, 4));

        assertTrue(new ClickPlanner(SIXTY_FOUR).plan(current, target).isEmpty());
    }

    @Test
    @DisplayName("an amount that is right but split differently still gets a plan")
    void sameTotalsDifferentSplitStillPlans() {
        CursorInventory current = CursorInventory.holding(
                List.of(filled(IRON, 32), filled(IRON, 32)), SIXTY_FOUR);
        SlotTarget target = target(filled(IRON, 64), SlotTarget.SlotState.EMPTY);

        assertTrue(replayReaches(current, target));
    }

    @Test
    @DisplayName("a target that wants an amount the container cannot stack gets no plan")
    void anImpossibleAmountGetsNoPlan() {
        // Sixty-four is the most one cell holds, so a lone stack of 100 cannot be
        // reached from two stacks that the rules refuse to merge past 64.
        CursorInventory current = CursorInventory.holding(
                List.of(filled(IRON, 50), filled(IRON, 50)), SIXTY_FOUR);
        SlotTarget target = target(filled(IRON, 100), SlotTarget.SlotState.EMPTY);

        assertTrue(new ClickPlanner(SIXTY_FOUR).plan(current, target).isEmpty());
    }

    @Test
    @DisplayName("a full container with a stack to move still finds room by moving through the cursor")
    void aFullContainerCanStillBeRearranged() {
        CursorInventory current = CursorInventory.holding(
                List.of(filled(GOLD, 64), filled(IRON, 64), filled(COAL, 64)), SIXTY_FOUR);
        SlotTarget target = target(filled(IRON, 64), filled(GOLD, 64), filled(COAL, 64));

        assertTrue(replayReaches(current, target));
    }

    @Test
    @DisplayName("empty cells move to the end without touching the stacks already placed")
    void holesAreFilledByMovingTheStacksBeforeThem() {
        CursorInventory current = CursorInventory.holding(List.of(
                filled(IRON, 4), SlotTarget.SlotState.EMPTY, filled(GOLD, 2)), SIXTY_FOUR);
        SlotTarget target = target(filled(IRON, 4), filled(GOLD, 2), SlotTarget.SlotState.EMPTY);

        List<Click> plan = new ClickPlanner(SIXTY_FOUR).plan(current, target);

        assertFalse(plan.isEmpty());
        assertTrue(replayReaches(current, target));
    }

    @Test
    @DisplayName("a container that is already settled is reported settled")
    void isSettledReadsTheSameWayAsAnEmptyPlan() {
        CursorInventory current = CursorInventory.holding(
                List.of(filled(IRON, 10)), SIXTY_FOUR);
        SlotTarget settled = target(filled(IRON, 10));
        SlotTarget moved = target(SlotTarget.SlotState.EMPTY, filled(IRON, 10));

        ClickPlanner planner = new ClickPlanner(SIXTY_FOUR);

        assertTrue(planner.isSettled(current, settled));
        assertFalse(planner.isSettled(current, moved));
    }

    private static List<List<Integer>> permutations(List<Integer> values) {
        List<List<Integer>> result = new ArrayList<>();
        permute(new ArrayList<>(values), 0, result);
        return result;
    }

    private static void permute(List<Integer> values, int at, List<List<Integer>> result) {
        if (at == values.size()) {
            result.add(List.copyOf(values));
            return;
        }
        for (int index = at; index < values.size(); index++) {
            java.util.Collections.swap(values, at, index);
            permute(values, at + 1, result);
            java.util.Collections.swap(values, at, index);
        }
    }
}
