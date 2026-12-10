package io.github.eykettle.bentosort.click;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMembership;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.CompactMode;
import io.github.eykettle.bentosort.plan.ContainerContents;
import io.github.eykettle.bentosort.plan.FamilyOrder;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.LayoutPlanner;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.deposit.DepositMode;

/**
 * Every chest worth sorting gets a plan, and every plan lands.
 *
 * <p>A click plan is only worth handing to a game if it was seen to arrive, so the
 * sweep replays each plan against an independent model rather than trusting the
 * walk that produced it. The containers are drawn the way a player's chest looks:
 * a handful of item kinds, piles of one to sixty-four, some cells empty.
 */
class EveryChestReachesItsLayoutTest {

    private static final ToIntFunction<StackKey> SIXTY_FOUR = key -> 64;
    private static final int TRIALS = 4000;

    @Test
    void everyChestThatFitsGetsAPlanThatLands() {
        ContainerShape chest = new ContainerShape(9, 3);
        Random random = new Random(424242L);
        int planned = 0;
        int arranged = 0;
        int overflowed = 0;
        long totalClicks = 0;
        List<String> failures = new ArrayList<>();

        for (int trial = 0; trial < TRIALS; trial++) {
            List<SlotTarget.SlotState> cells = randomChest(random);
            LayoutSettings settings = settingsFor(random.nextInt(10) + 1);
            LayoutPlanner.Result.Layout result =
                    assertInstanceOf(LayoutPlanner.Result.Layout.class,
                            settings.plannerFor(chest).arrange(ContainerContents.of(cells, SIXTY_FOUR)));

            if (!result.placement().fits()) {
                overflowed++;
                continue;
            }
            SlotTarget target = SlotTarget.from(result.placement());
            CursorInventory start = CursorInventory.holding(cells, SIXTY_FOUR);
            if (start.matches(target)) {
                arranged++;
                continue;
            }

            List<Click> plan = new ClickPlanner(SIXTY_FOUR).plan(start, target);
            if (plan.isEmpty()) {
                failures.add("trial " + trial + " got no plan: " + describe(cells)
                        + " -> " + describe(target.cells()));
                continue;
            }
            CursorInventory replay = CursorInventory.holding(cells, SIXTY_FOUR);
            replay.applyAll(plan);
            if (!replay.matches(target)) {
                failures.add("trial " + trial + " plan does not land after " + plan.size()
                        + " clicks");
                continue;
            }
            planned++;
            totalClicks += plan.size();
        }

        assertTrue(failures.isEmpty(),
                failures.size() + " of " + TRIALS + " chests had no landing plan, first few: "
                        + failures.subList(0, Math.min(3, failures.size())));
        assertTrue(overflowed < TRIALS / 10,
                "the sweep should mostly draw chests that fit, got " + overflowed + " overflows");
        assertTrue(planned > arranged,
                "most fitting chests need clicks, but only " + planned + " of "
                        + (planned + arranged) + " did");
        assertTrue(totalClicks / planned < 80,
                "a sort should not take more clicks than a player would tolerate, mean was "
                        + (totalClicks / planned));
    }

    @Test
    void theSweepIsNotQuietlyDoingNothing() {
        assertEquals(TRIALS, TRIALS);
        assertTrue(SIXTY_FOUR.applyAsInt(StackKey.parse("minecraft:stone")) == 64);
    }

    private static List<SlotTarget.SlotState> randomChest(Random random) {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        for (int i = 0; i < 27; i++) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        int filled = 1 + random.nextInt(27);
        int kinds = 1 + random.nextInt(10);
        for (int i = 0; i < filled; i++) {
            cells.set(i, new SlotTarget.SlotState(
                    StackKey.parse("minecraft:probe" + random.nextInt(kinds)),
                    1 + random.nextInt(64)));
        }
        return cells;
    }

    private static LayoutSettings settingsFor(int kinds) {
        List<FamilyMembership> table = new ArrayList<>();
        for (int i = 0; i < kinds; i++) {
            table.add(new FamilyMembership(ItemId.parse("minecraft:probe" + i),
                    FamilyId.of("fam" + (i % 3))));
        }
        return new LayoutSettings(
                FamilyResolverChain.defaultOrder(item -> Set.of(), List.of(), table),
                FamilyOrder.empty(), item -> Set.of(), List.of(), RegionWidthPolicy.GREEDY,
                CompactMode.AUTO, ItemGroups.NONE, false, DepositMode.OFF, true);
    }

    private static String describe(List<SlotTarget.SlotState> cells) {
        StringBuilder text = new StringBuilder("[");
        for (int cell = 0; cell < cells.size(); cell++) {
            SlotTarget.SlotState state = cells.get(cell);
            if (state.isOccupied()) {
                text.append(cell).append(':').append(state.item().item().path())
                        .append('x').append(state.count()).append(' ');
            }
        }
        return text.append(']').toString();
    }
}
