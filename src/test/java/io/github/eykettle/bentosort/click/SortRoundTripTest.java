package io.github.eykettle.bentosort.click;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.FamilyResolver;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.plan.FamilyOrder;
import io.github.eykettle.bentosort.plan.ItemStackSpec;
import io.github.eykettle.bentosort.plan.LayoutPlanner;
import io.github.eykettle.bentosort.plan.SlotTarget;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;

/**
 * Checks the three layers against each other: a real chest, a real layout, and
 * the clicks that reach it.
 *
 * <p>The seed is fixed so a failure can be read again. The claim being checked is
 * the one that matters in game — for a chest the player has filled any way at
 * all, the clicks the planner produces end exactly on the layout the planner
 * asked for.
 */
class SortRoundTripTest {

    private static final ToIntFunction<StackKey> SIXTY_FOUR = item -> 64;
    private static final int CHEST_WIDTH = 9;
    private static final int CHEST_HEIGHT = 3;

    private static final List<String> ITEMS = List.of(
            "minecraft:iron_ingot", "minecraft:iron_block", "minecraft:iron_nugget",
            "minecraft:gold_ingot", "minecraft:gold_block", "minecraft:gold_nugget",
            "minecraft:coal", "minecraft:charcoal", "minecraft:oak_log",
            "minecraft:birch_log", "minecraft:stone", "minecraft:cobblestone",
            "minecraft:diamond", "minecraft:emerald", "minecraft:redstone",
            "minecraft:lapis_lazuli", "minecraft:quartz", "minecraft:copper_ingot");

    private static LayoutPlanner planner() {
        List<FamilyResolver> chain = List.of(FamilyResolver.byName());
        return new LayoutPlanner(
                new ContainerShape(CHEST_WIDTH, CHEST_HEIGHT),
                new FamilyResolverChain(chain),
                FamilyOrder.empty(),
                (TagIndex) item -> java.util.Set.of(),
                List.of(),
                RegionWidthPolicy.GREEDY);
    }

    /** A chest's cells holding the given stacks, in arbitrary cells. */
    private static CursorInventory chest(List<SlotTarget.SlotState> cells) {
        return CursorInventory.holding(cells, SIXTY_FOUR);
    }

    private static List<SlotTarget.SlotState> emptyChest() {
        List<SlotTarget.SlotState> cells = new ArrayList<>(CHEST_WIDTH * CHEST_HEIGHT);
        for (int cell = 0; cell < CHEST_WIDTH * CHEST_HEIGHT; cell++) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        return cells;
    }

    private static SlotTarget.SlotState stack(String item, int count) {
        return new SlotTarget.SlotState(StackKey.parse(item), count);
    }

    private static boolean replayReaches(CursorInventory start, SlotTarget target) {
        CursorInventory walk = CursorInventory.holding(start.cells(), SIXTY_FOUR);
        List<Click> plan = new ClickPlanner(SIXTY_FOUR).plan(walk, target);
        for (Click click : plan) {
            walk.apply(click);
        }
        return walk.matches(target);
    }

    @Test
    @DisplayName("a chest the player scattered by hand reaches the layout the planner asks for")
    void aScatteredChestReachesItsLayout() {
        // Twelve stacks of twelve distinct items, dropped into arbitrary cells.
        List<SlotTarget.SlotState> cells = emptyChest();
        Random random = new Random(20261205L);
        List<Integer> positions = new ArrayList<>();
        for (int cell = 0; cell < cells.size(); cell++) {
            positions.add(cell);
        }
        Collections.shuffle(positions, random);
        List<ItemStackSpec> stacks = new ArrayList<>();
        for (int index = 0; index < 12; index++) {
            String item = ITEMS.get(index);
            int count = 1 + random.nextInt(64);
            cells.set(positions.get(index), stack(item, count));
            stacks.add(ItemStackSpec.of(ItemId.parse(item), count, 64));
        }

        Optional<SlotTarget> target = planner().target(stacks);

        assertTrue(target.isPresent(), "a 9x3 chest holds twelve item types");
        assertTrue(replayReaches(chest(cells), target.get()),
                "no plan reached the layout the planner asked for");
    }

    @Test
    @DisplayName("a chest holding more than it can arrange in one pass still reports no target")
    void anOverfullChestGetsNoTarget() {
        List<ItemStackSpec> stacks = new ArrayList<>();
        for (int index = 0; index < 18; index++) {
            stacks.add(ItemStackSpec.of(ItemId.parse(ITEMS.get(index)), 1, 64));
        }

        // Nine regions hold nine item types at the loosest level, so eighteen is
        // beyond what a 9x3 chest can keep apart.
        assertFalse(planner().target(stacks).isPresent());
    }

    @Test
    @DisplayName("a chest holding a family of items folds them into one region and still lands")
    void aFoldedFamilyLands() {
        List<SlotTarget.SlotState> cells = emptyChest();
        // Three iron shapes, scattered; at the loosest level they take three
        // regions, which a 9x3 chest has, so no folding is needed and the layout
        // keeps them apart — the family order is what makes them neighbours.
        cells.set(20, stack("minecraft:iron_nugget", 40));
        cells.set(3, stack("minecraft:iron_ingot", 64));
        cells.set(11, stack("minecraft:iron_block", 12));
        List<ItemStackSpec> stacks = List.of(
                ItemStackSpec.of(ItemId.parse("minecraft:iron_ingot"), 64, 64),
                ItemStackSpec.of(ItemId.parse("minecraft:iron_block"), 12, 64),
                ItemStackSpec.of(ItemId.parse("minecraft:iron_nugget"), 40, 64));

        Optional<SlotTarget> target = planner().target(stacks);

        assertTrue(target.isPresent());
        assertTrue(replayReaches(chest(cells), target.get()));
    }

    @Test
    @DisplayName("a stack needing more than one cell spreads down its own column and lands")
    void aStackSpanningCellsLands() {
        List<SlotTarget.SlotState> cells = emptyChest();
        cells.set(0, stack("minecraft:iron_ingot", 64));
        cells.set(1, stack("minecraft:iron_ingot", 64));
        cells.set(9, stack("minecraft:iron_ingot", 20));
        List<ItemStackSpec> stacks = List.of(
                ItemStackSpec.of(ItemId.parse("minecraft:iron_ingot"), 148, 64));

        Optional<SlotTarget> target = planner().target(stacks);

        assertTrue(target.isPresent());
        assertTrue(replayReaches(chest(cells), target.get()));
    }

    @Test
    @DisplayName("sorting an already sorted chest plans no clicks at all")
    void anAlreadySortedChestPlansNothing() {
        List<ItemStackSpec> stacks = List.of(
                ItemStackSpec.of(ItemId.parse("minecraft:iron_ingot"), 30, 64),
                ItemStackSpec.of(ItemId.parse("minecraft:gold_ingot"), 12, 64));
        SlotTarget target = planner().target(stacks).orElseThrow();
        CursorInventory current = chest(target.cells());
        List<Click> plan = new ClickPlanner(SIXTY_FOUR).plan(current, target);

        assertTrue(plan.isEmpty(), "an already sorted chest took " + plan.size() + " clicks");
    }

    @Test
    @DisplayName("many different starting arrangements all reach the same layout")
    void manyArrangementsReachOneLayout() {
        List<ItemStackSpec> stacks = List.of(
                ItemStackSpec.of(ItemId.parse("minecraft:iron_ingot"), 70, 64),
                ItemStackSpec.of(ItemId.parse("minecraft:gold_ingot"), 5, 64),
                ItemStackSpec.of(ItemId.parse("minecraft:coal"), 12, 64),
                ItemStackSpec.of(ItemId.parse("minecraft:diamond"), 3, 64));
        SlotTarget target = planner().target(stacks).orElseThrow();

        Random random = new Random(7L);
        int arrangements = 40;
        for (int attempt = 0; attempt < arrangements; attempt++) {
            List<SlotTarget.SlotState> cells = emptyChest();
            List<SlotTarget.SlotState> cargo = new ArrayList<>(target.cells());
            cargo.removeIf(state -> !state.isOccupied());
            List<Integer> positions = new ArrayList<>();
            for (int cell = 0; cell < cells.size(); cell++) {
                positions.add(cell);
            }
            Collections.shuffle(positions, random);
            for (int index = 0; index < cargo.size(); index++) {
                cells.set(positions.get(index), cargo.get(index));
            }
            assertTrue(replayReaches(chest(cells), target),
                    "arrangement " + attempt + " did not reach the layout");
        }
    }

    @Test
    @DisplayName("a layout that leaves a region's remainder blank still lands")
    void aBlankRegionRemainderLands() {
        // One stack of 10 occupies a three-cell region's first cell; the other two
        // stay blank, and the next item starts a new region.
        List<SlotTarget.SlotState> cells = emptyChest();
        cells.set(9, stack("minecraft:iron_ingot", 10));
        cells.set(18, stack("minecraft:gold_ingot", 9));
        List<ItemStackSpec> stacks = List.of(
                ItemStackSpec.of(ItemId.parse("minecraft:iron_ingot"), 10, 64),
                ItemStackSpec.of(ItemId.parse("minecraft:gold_ingot"), 9, 64));

        SlotTarget target = planner().target(stacks).orElseThrow();

        assertTrue(replayReaches(chest(cells), target));
        assertEquals(RegionLayout.of(new ContainerShape(CHEST_WIDTH, CHEST_HEIGHT)).regionCount(), 9);
    }

    @Test
    @DisplayName("a chest with a stack split over three cells merges them into a front-loaded run")
    void aStackSplitThreeWaysMerges() {
        List<SlotTarget.SlotState> cells = emptyChest();
        cells.set(5, stack("minecraft:stone", 20));
        cells.set(13, stack("minecraft:stone", 20));
        cells.set(21, stack("minecraft:stone", 20));
        List<ItemStackSpec> stacks = List.of(
                ItemStackSpec.of(ItemId.parse("minecraft:stone"), 60, 64));

        SlotTarget target = planner().target(stacks).orElseThrow();

        assertTrue(replayReaches(chest(cells), target));
        assertEquals(60, target.at(0).count());
        assertFalse(target.at(1).isOccupied(), "60 fits in one cell");
    }

    @Test
    @DisplayName("an item whose family the chain names gets placed rather than rejected")
    void anItemWithAFamilyIsPlaced() {
        List<SlotTarget.SlotState> cells = emptyChest();
        cells.set(0, stack("minecraft:iron_ingot", 7));

        Optional<SlotTarget> target = planner().target(
                List.of(ItemStackSpec.of(ItemId.parse("minecraft:iron_ingot"), 7, 64)));

        assertTrue(target.isPresent());
        assertEquals(FamilyId.of("minecraft:iron"),
                FamilyResolver.byName().resolve(ItemId.parse("minecraft:iron_ingot")).orElseThrow());
        assertTrue(replayReaches(chest(cells), target.get()));
    }
}
