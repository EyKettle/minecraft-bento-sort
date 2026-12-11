package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.click.CursorInventory;
import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMembership;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/**
 * The width policy has to reach the layout, not sit in the settings unused.
 *
 * <p>Both policies give a nine-wide container three columns of three, so a chest
 * cannot tell them apart. A seven-wide container can: the greedy cut leaves a
 * one-cell column and the even cut trades a three for two twos. Every assertion
 * here therefore starts from a container the two policies cut differently.
 */
class WidthPolicyReachTest {

    private static final ToIntFunction<StackKey> SIXTY_FOUR = key -> 64;

    private static LayoutSettings settings(RegionWidthPolicy policy) {
        return new LayoutSettings(
                FamilyResolverChain.defaultOrder(item -> Set.of(), List.of(),
                        List.of(new FamilyMembership(ItemId.parse("minecraft:iron_ingot"),
                                FamilyId.of("iron")))),
                FamilyOrder.empty(),
                item -> Set.of(),
                List.of(),
                policy,
                CompactMode.AUTO,
                ItemGroups.NONE,
                false,
                DepositMode.OFF,
                true);
    }

    private static SlotTarget.SlotState stack(String item, int count) {
        return new SlotTarget.SlotState(StackKey.parse(item), count);
    }

    private static List<SlotTarget.SlotState> container(int cells) {
        List<SlotTarget.SlotState> contents = new ArrayList<>(cells);
        for (int cell = 0; cell < cells; cell++) {
            contents.add(SlotTarget.SlotState.EMPTY);
        }
        return contents;
    }

    @Test
    void theSettingsCutTheContainerTheWayTheySay() {
        ContainerShape sevenWide = new ContainerShape(7, 2);

        RegionLayout greedy = settings(RegionWidthPolicy.GREEDY).layoutOf(sevenWide);
        RegionLayout even = settings(RegionWidthPolicy.EVEN).layoutOf(sevenWide);

        assertEquals(RegionWidthPolicy.GREEDY, greedy.policy());
        assertEquals(RegionWidthPolicy.EVEN, even.policy());
        assertEquals(1, greedy.regions().getLast().cellCount(),
                "the greedy cut should leave a one-cell column");
        assertEquals(2, even.regions().getLast().cellCount(),
                "the even cut should leave a two-cell column");
    }

    @Test
    void thePolicyReachesThePlanner() {
        ContainerShape sevenWide = new ContainerShape(7, 2);

        assertEquals(RegionWidthPolicy.GREEDY,
                settings(RegionWidthPolicy.GREEDY).plannerFor(sevenWide).widthPolicy());
        assertEquals(RegionWidthPolicy.EVEN,
                settings(RegionWidthPolicy.EVEN).plannerFor(sevenWide).widthPolicy());
    }

    @Test
    void anEmptyContainerIsAlreadyArrangedUnderBothPolicies() {
        ContainerShape sevenWide = new ContainerShape(7, 2);
        List<SlotTarget.SlotState> contents = container(14);
        SortDecision greedy = SortDecision.wholeContainer(contents, sevenWide,
                settings(RegionWidthPolicy.GREEDY), SIXTY_FOUR, FrozenCells.none());
        SortDecision even = SortDecision.wholeContainer(contents, sevenWide,
                settings(RegionWidthPolicy.EVEN), SIXTY_FOUR, FrozenCells.none());
        assertInstanceOf(SortDecision.AlreadyArranged.class, greedy);
        assertInstanceOf(SortDecision.AlreadyArranged.class, even);
    }

    @Test
    void aStripIsReadFromTheCutThePlayerChose() {
        List<OwnedSlot> slots = new ArrayList<>();
        for (int column = 0; column < 7; column++) {
            for (int row = 0; row < 2; row++) {
                slots.add(new OwnedSlot(100 + column * 2 + row,
                        8 + column * 18, 18 + row * 18, 1, row * 7 + column, true));
            }
        }
        SortableArea area = SortableArea.of(slots, 1, -1).orElseThrow();
        int hovered = area.grid().cellIndexOf(113);
        assertEquals(13, hovered);
        assertEquals(113, area.menuIndexOf(hovered));
        LayoutSettings greedy = settings(RegionWidthPolicy.GREEDY);
        LayoutSettings even = settings(RegionWidthPolicy.EVEN);
        assertEquals(List.of(13), SortRun.stripAt(area, hovered, greedy).orElseThrow().cellIndices());
        assertEquals(List.of(12, 13), SortRun.stripAt(area, hovered, even).orElseThrow().cellIndices());

        List<SlotTarget.SlotState> contents = container(14);
        contents.set(12, stack("minecraft:dirt", 64));
        contents.set(13, stack("minecraft:coal", 64));
        List<SlotTarget.SlotState> before = List.copyOf(contents);
        SortRequest request = SortRequest.press(area, hovered, false);
        var unchanged = assertInstanceOf(SortRun.Start.Stopped.class,
                SortRun.press(request, contents, greedy, SIXTY_FOUR, 1, false,
                        ClickPace.INSTANT, FrozenCells.none()));
        assertEquals("bento-sort.notice.already-arranged", unchanged.message().key());
        SortRun run = assertInstanceOf(SortRun.Start.Started.class,
                SortRun.press(request, contents, even, SIXTY_FOUR, 1, false,
                        ClickPace.INSTANT, FrozenCells.none())).run();
        CursorInventory walk = CursorInventory.holding(contents, SIXTY_FOUR);
        boolean finished = false;
        int sent = 0;
        for (int step = 0; step < contents.size() * 64 * 4; step++) {
            var outcome = run.step(1, true, true);
            if (outcome instanceof SortRun.Outcome.Send send) {
                assertTrue(List.of(12, 13).contains(send.click().cell()));
                walk.apply(send.click());
                sent++;
            } else {
                assertInstanceOf(SortRun.Outcome.Finished.class, outcome);
                finished = true;
                break;
            }
        }
        assertTrue(finished);
        assertTrue(sent > 0);
        assertEquals(0, walk.carriedCount());
        assertNull(walk.carriedItem());
        List<SlotTarget.SlotState> expected = new ArrayList<>(before);
        expected.set(12, stack("minecraft:coal", 64));
        expected.set(13, stack("minecraft:dirt", 64));
        assertEquals(expected, walk.cells());
        assertEquals(before, contents);
    }

    @Test
    void aWiderContainerIsCutDifferentlyOnlyWhereItHasToBe() {
        RegionLayout greedy = settings(RegionWidthPolicy.GREEDY)
                .layoutOf(new ContainerShape(9, 3));
        RegionLayout even = settings(RegionWidthPolicy.EVEN)
                .layoutOf(new ContainerShape(9, 3));

        assertEquals(greedy.regionCount(), even.regionCount(),
                "nine divides into three threes both ways");
        assertEquals(greedy.regions().getFirst().cellCount(),
                even.regions().getFirst().cellCount());
    }

    @Test
    void theTwoPoliciesReallyDoDiffer() {
        RegionLayout wideGreedy = settings(RegionWidthPolicy.GREEDY)
                .layoutOf(new ContainerShape(7, 2));
        RegionLayout wideEven = settings(RegionWidthPolicy.EVEN)
                .layoutOf(new ContainerShape(7, 2));

        List<Integer> greedyWidths = new ArrayList<>();
        for (var region : wideGreedy.regions()) {
            greedyWidths.add(region.cellCount());
        }
        List<Integer> evenWidths = new ArrayList<>();
        for (var region : wideEven.regions()) {
            evenWidths.add(region.cellCount());
        }
        assertNotEquals(greedyWidths, evenWidths,
                "if these were equal the policy would not be reaching the cut at all");
        assertTrue(greedyWidths.contains(1), "the greedy cut leaves a one-cell column");
        assertTrue(!evenWidths.contains(1), "the even cut leaves no one-cell column");
    }
}
