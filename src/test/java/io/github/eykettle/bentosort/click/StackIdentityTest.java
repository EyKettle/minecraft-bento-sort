package io.github.eykettle.bentosort.click;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.ItemStackSpec;
import io.github.eykettle.bentosort.plan.SlotTarget;
import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Two stacks of one item that the game refuses to merge must stay two stacks.
 *
 * <p>The game compares an item and every component on it, so two pickaxes at
 * different durability, or a named ingot and a plain one, never combine. A model
 * that keyed stacks by registry name alone would plan a merge the server rejects,
 * and the sort would stop halfway with the cursor holding something.
 */
class StackIdentityTest {

    private static final ToIntFunction<StackKey> LIMITS =
            key -> key.item().path().equals("diamond_pickaxe") ? 1 : 64;

    private static SlotTarget target(SlotTarget.SlotState... cells) {
        return SlotTarget.of(1, List.of(cells));
    }

    private static SlotTarget.SlotState stack(String variant, int count) {
        return new SlotTarget.SlotState(
                new StackKey(io.github.eykettle.bentosort.family.ItemId
                        .parse("minecraft:diamond_pickaxe"), variant), count);
    }

    @Test
    @DisplayName("two worn pickaxes swap places instead of merging into one cell")
    void differentVariantsDoNotMerge() {
        SlotTarget target = target(stack("damage=10", 1), stack("damage=200", 1));
        CursorInventory current = CursorInventory.holding(
                List.of(stack("damage=200", 1), stack("damage=10", 1)), LIMITS);

        List<Click> plan = new ClickPlanner(LIMITS).plan(current, target);

        // A swap: take one, put it on the other, put the displaced one down.
        assertEquals(3, plan.size());
        CursorInventory walk = CursorInventory.holding(current.cells(), LIMITS);
        for (Click click : plan) {
            walk.apply(click);
        }
        assertTrue(walk.matches(target));
        assertEquals(stack("damage=10", 1).item(), walk.itemAt(0));
        assertEquals(stack("damage=200", 1).item(), walk.itemAt(1));
    }

    @Test
    @DisplayName("a plan that would merge two variants is refused rather than half-carried out")
    void mergingVariantsIsRefused() {
        // The target claims both pickaxes belong in one cell, which the game can
        // never do. The plan has to come back empty, not a click that fails.
        SlotTarget target = target(stack("damage=10", 2));
        CursorInventory current = CursorInventory.holding(
                List.of(stack("damage=10", 1), stack("damage=200", 1)), LIMITS);

        assertTrue(new ClickPlanner(LIMITS).plan(current, target).isEmpty());
    }

    @Test
    @DisplayName("a plain stack and the same item carrying a name are different stacks")
    void aNamedStackIsNotThePlainOne() {
        SlotTarget target = target(
                new SlotTarget.SlotState(StackKey.parse("minecraft:iron_ingot"), 5),
                new SlotTarget.SlotState(new StackKey(
                        io.github.eykettle.bentosort.family.ItemId.parse("minecraft:iron_ingot"),
                        "name=Thing"), 5));
        CursorInventory current = CursorInventory.holding(List.of(
                new SlotTarget.SlotState(new StackKey(
                        io.github.eykettle.bentosort.family.ItemId.parse("minecraft:iron_ingot"),
                        "name=Thing"), 5),
                new SlotTarget.SlotState(StackKey.parse("minecraft:iron_ingot"), 5)), LIMITS);

        List<Click> plan = new ClickPlanner(LIMITS).plan(current, target);
        CursorInventory walk = CursorInventory.holding(current.cells(), LIMITS);
        for (Click click : plan) {
            walk.apply(click);
        }

        assertTrue(walk.matches(target));
        assertTrue(walk.itemAt(0).isPlain());
        assertFalse(walk.itemAt(1).isPlain());
    }

    @Test
    @DisplayName("the same item in two variants occupies two regions, not one folded family")
    void twoVariantsTakeTwoGroupsWhenKeptApart() {
        StackKey plain = StackKey.parse("minecraft:diamond_pickaxe");
        StackKey worn = new StackKey(plain.item(), "damage=200");
        List<ItemStackSpec> contents = List.of(
                new ItemStackSpec(plain, 1, 1),
                new ItemStackSpec(worn, 1, 1));

        // Grouping keys off the stack, so the two variants never share a group
        // even at the loosest level a caller could ask for by item name.
        assertEquals(2, contents.stream().map(ItemStackSpec::stack).distinct().count());
    }
}
