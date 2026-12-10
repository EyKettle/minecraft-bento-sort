package io.github.eykettle.bentosort.stacks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.click.Click;
import io.github.eykettle.bentosort.click.ClickPlanner;
import io.github.eykettle.bentosort.click.CursorInventory;
import io.github.eykettle.bentosort.deposit.DepositPlanner;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.fixtures.IdentityStacks;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.CompressionLevel;
import io.github.eykettle.bentosort.plan.ContainerContents;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class GameStacksTest {
    private static SlotState state(ItemStack stack) {
        return new SlotState(GameStacks.keyOf(stack), stack.getCount());
    }

    private static List<SlotState> emptyCells() {
        return new ArrayList<>(Collections.nCopies(6, SlotState.EMPTY));
    }

    private static Map<StackKey, Integer> cargo(CursorInventory inventory) {
        Map<StackKey, Integer> cargo = new HashMap<>();
        for (SlotState cell : inventory.cells()) {
            if (cell.isOccupied()) {
                cargo.merge(cell.item(), cell.count(), Integer::sum);
            }
        }
        if (inventory.carriedItem() != null) {
            cargo.merge(inventory.carriedItem(), inventory.carriedCount(), Integer::sum);
        }
        return cargo;
    }

    private static SlotTarget assertReachesLayout(List<SlotState> cells) {
        var contents = ContainerContents.of(cells, ignored -> 64);
        SlotTarget target = LayoutSettings.defaults().plannerFor(new ContainerShape(3, 2))
                .target(contents).orElseThrow();
        CursorInventory walk = CursorInventory.holding(cells, ignored -> 64);
        Map<StackKey, Integer> before = cargo(walk);
        List<Click> clicks = new ClickPlanner(ignored -> 64).plan(walk, target);
        assertFalse(clicks.isEmpty());
        for (Click click : clicks) {
            walk.apply(click);
            assertEquals(before, cargo(walk));
        }
        assertTrue(walk.matches(target));
        assertEquals(0, walk.carriedCount());
        return target;
    }

    @Test
    void reverseComponentInsertionAggregates63Plus1AndReplaysOneKind() {
        ItemStack first = IdentityStacks.namedWithCost(false, 63);
        ItemStack second = IdentityStacks.namedWithCost(true, 1);
        assertTrue(ItemStack.isSameItemSameComponents(first, second));
        StackKey left = GameStacks.keyOf(first);
        StackKey right = GameStacks.keyOf(second);
        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        List<SlotState> cells = emptyCells();
        cells.set(0, state(first));
        cells.set(1, state(second));
        var contents = ContainerContents.of(cells, ignored -> 64);
        assertEquals(1, contents.size());
        assertEquals(64, contents.getFirst().count());
        SlotTarget target = assertReachesLayout(cells);
        assertEquals(1, target.occupiedCellCount());
        assertEquals(64, target.at(0).count());
        List<SlotState> stored = emptyCells();
        stored.set(0, state(first));
        var storage = new DepositPlanner.Storage(new ContainerShape(3, 2),
                LayoutSettings.defaults(), FrozenCells.none(), stored, Map.of(left, 64),
                List.of(1, 64, 64, 64, 64, 64));
        assertEquals(List.of(0), DepositPlanner.plan(storage, right, 1).orElseThrow().cells());
    }

    @Test
    void aCapturedKindSurvivesLaterOriginalCountAndComponentEdits() {
        ItemStack original = IdentityStacks.namedWithCost(false, 63);
        ItemStack before = original.copy();
        StackKey captured = GameStacks.keyOf(original);
        int hash = captured.hashCode();
        original.set(DataComponents.CUSTOM_NAME, Component.literal("After"));
        original.setCount(1);
        assertEquals(GameStacks.keyOf(before), captured);
        assertEquals(hash, captured.hashCode());
        assertNotEquals(GameStacks.keyOf(original), captured);
    }

    @Test
    void differentMapIdsStaySeparateThroughLayoutAndEveryClick() {
        ItemStack first = IdentityStacks.map(43, 2);
        ItemStack second = IdentityStacks.map(42, 3);
        assertFalse(ItemStack.isSameItemSameComponents(first, second));
        assertNotEquals(GameStacks.keyOf(first), GameStacks.keyOf(second));
        List<SlotState> cells = emptyCells();
        cells.set(1, state(first));
        cells.set(4, state(second));
        var contents = ContainerContents.of(cells, ignored -> 64);
        assertEquals(2, contents.size());
        var planner = LayoutSettings.defaults().plannerFor(new ContainerShape(3, 2));
        assertEquals(2, planner.group(contents, CompressionLevel.SEPARATE).orElseThrow().size());
        SlotTarget target = assertReachesLayout(cells);
        assertEquals(state(first), target.at(0));
        assertEquals(state(second), target.at(3));
    }

    @Test
    void textAndHashCollisionsDoNotMergeKindsOrBorrowTheirRegions() {
        ItemStack first = IdentityStacks.collision(1, 1);
        ItemStack second = IdentityStacks.collision(2, 1);
        StackKey left = GameStacks.keyOf(first);
        StackKey right = GameStacks.keyOf(second);
        assertFalse(ItemStack.isSameItemSameComponents(first, second));
        assertEquals(left.toString(), right.toString());
        assertEquals(left.hashCode(), right.hashCode());
        assertNotEquals(left, right);
        List<SlotState> cells = emptyCells();
        cells.set(0, state(first));
        var settings = LayoutSettings.defaults();
        var planner = settings.plannerFor(new ContainerShape(3, 2));
        var contents = ContainerContents.of(List.of(state(first), state(second)), ignored -> 64);
        assertEquals(2, contents.size());
        assertEquals(2, planner.group(contents, CompressionLevel.SEPARATE).orElseThrow().size());
        var storage = new DepositPlanner.Storage(new ContainerShape(3, 2), settings,
                FrozenCells.none(), cells, Map.of(left, 64, right, 64),
                List.of(0, 64, 64, 64, 64, 64));
        assertEquals(List.of(3), DepositPlanner.plan(storage, right, 1).orElseThrow().cells());
    }
}
