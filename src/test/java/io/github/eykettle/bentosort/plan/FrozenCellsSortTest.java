package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMembership;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A sort leaves the cells holding a bundle or a shulker box exactly as it found them.
 *
 * <p>Before a swap the game asks the item in a cell whether it takes the click over,
 * and an item that does keeps the carried stack instead of exchanging with it. A
 * sort that clicked such a cell would not move the item, it would empty what was
 * carried into it. What these tests pin down is that the cells stay out of the
 * layout, out of the reading, and out of the clicks, and that the player is told
 * when they are in the way rather than being shown a sorted container that silently
 * lost something.
 */
class FrozenCellsSortTest {

    private static final ToIntFunction<StackKey> SIXTY_FOUR = key -> 64;
    private static final ContainerShape CHEST = new ContainerShape(9, 3);

    private static StackKey stack(String name) {
        return StackKey.of(ItemId.parse("minecraft:" + name));
    }

    private static SlotTarget.SlotState filled(String name, int count) {
        return new SlotTarget.SlotState(stack(name), count);
    }

    private static LayoutSettings settings() {
        return new LayoutSettings(
                FamilyResolverChain.defaultOrder(item -> Set.of(), List.of(),
                        List.of(new FamilyMembership(ItemId.parse("minecraft:iron_ingot"),
                                FamilyId.of("iron")))),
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

    private static List<SlotTarget.SlotState> chest() {
        List<SlotTarget.SlotState> cells = new ArrayList<>(27);
        for (int index = 0; index < 27; index++) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        return cells;
    }

    @Test
    @DisplayName("a frozen cell is not part of what gets laid out")
    void aFrozenCellIsNotReadIntoTheLayout() {
        List<SlotTarget.SlotState> cells = chest();
        cells.set(0, filled("iron_ingot", 64));
        cells.set(1, filled("bundle", 1));

        List<ItemStackSpec> counted = ContainerContents.of(cells, FrozenCells.at(List.of(1)),
                SIXTY_FOUR);

        assertEquals(1, counted.size(), "only the iron is laid out: " + counted);
        assertEquals(stack("iron_ingot"), counted.getFirst().stack());
    }

    @Test
    @DisplayName("a frozen cell keeps its contents in the target, so nothing moves into it")
    void aFrozenCellKeepsWhatItHolds() {
        List<SlotTarget.SlotState> cells = chest();
        cells.set(0, filled("coal", 64));
        cells.set(1, filled("bundle", 1));
        cells.set(2, filled("coal", 64));

        LayoutPlanner planner = settings().plannerFor(CHEST).withFrozen(FrozenCells.at(List.of(1)));
        LayoutPlanner.Result.Layout result =
                assertInstanceOf(LayoutPlanner.Result.Layout.class,
                        planner.arrange(ContainerContents.of(cells, FrozenCells.at(List.of(1)),
                                SIXTY_FOUR)));
        SlotTarget target =
                SlotTarget.from(result.placement(), cells, FrozenCells.at(List.of(1)));

        assertEquals(stack("bundle"), target.at(1).item(),
                "the bundle stays where it was");
    }

    @Test
    @DisplayName("no click of a whole-container sort lands on a frozen cell")
    void noClickTouchesAFrozenCell() {
        List<SlotTarget.SlotState> cells = chest();
        // A bundle in the middle of the first strip, iron on both sides of it:
        // the sort would want to put those two stacks together.
        cells.set(0, filled("iron_ingot", 10));
        cells.set(1, filled("bundle", 1));
        cells.set(2, filled("iron_ingot", 10));

        FrozenCells frozen = FrozenCells.at(List.of(1));
        SortDecision decision = SortDecision.wholeContainer(cells, CHEST, settings(),
                SIXTY_FOUR, frozen);

        SortDecision.Clicks clicks = assertInstanceOf(SortDecision.Clicks.class, decision);
        for (var click : clicks.clicks()) {
            assertFalse(frozen.contains(click.cell()),
                    "click at " + click.cell() + " lands on a protected cell");
        }
    }

    @Test
    @DisplayName("a chest holding a bag still sorts, and the bag is not capacity it lacks")
    void aChestWithABagStillSorts() {
        List<SlotTarget.SlotState> cells = chest();
        cells.set(0, filled("bundle", 1));
        cells.set(1, filled("iron_ingot", 64));
        cells.set(9, filled("iron_ingot", 64));

        FrozenCells frozen = FrozenCells.at(List.of(0));
        SortDecision decision = SortDecision.wholeContainer(cells, CHEST, settings(),
                SIXTY_FOUR, frozen);

        // The bundle leaves the layout with its own contents, so nothing it holds is
        // asked for room. The iron still moves — two full stacks only read as a pair
        // once they sit next to each other — and the bag is not clicked to do it.
        SortDecision.Clicks clicks = assertInstanceOf(SortDecision.Clicks.class, decision);
        for (var click : clicks.clicks()) {
            assertFalse(frozen.contains(click.cell()),
                    "click at " + click.cell() + " lands on the bag's cell");
        }
    }

    @Test
    @DisplayName("a container with every cell protected has nothing a sort may move")
    void aFullyProtectedContainerIsArranged() {
        List<SlotTarget.SlotState> cells = chest();
        for (int index = 0; index < 27; index++) {
            cells.set(index, filled("bundle", 1));
        }

        SortDecision decision = SortDecision.wholeContainer(cells, CHEST, settings(),
                SIXTY_FOUR, FrozenCells.at(range(27)));

        assertInstanceOf(SortDecision.AlreadyArranged.class, decision);
    }

    private static List<Integer> range(int count) {
        List<Integer> cells = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            cells.add(index);
        }
        return cells;
    }

    @Test
    @DisplayName("a strip whose cells are all frozen is refused by the press, not sorted")
    void aStripOfFrozenCellsIsRefused() {
        List<SlotTarget.SlotState> cells = chest();
        cells.set(0, filled("bundle", 1));
        cells.set(1, filled("bundle", 1));
        cells.set(2, filled("bundle", 1));

        SortDecision decision = SortDecision.singleRegion(cells, List.of(),
                settings(), SIXTY_FOUR);

        assertInstanceOf(SortDecision.CannotRearrange.class, decision);
    }
}
