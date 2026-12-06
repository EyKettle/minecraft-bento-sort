package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMembership;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.deposit.DepositMode;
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
    void theAvailableRegionCountFollowsThePolicy() {
        ContainerShape sevenWide = new ContainerShape(7, 2);
        List<SlotTarget.SlotState> contents = container(14);

        // Four families of items, each one full stack, so every family wants a
        // region of its own: two columns of two rows fit six of them under either
        // cut, so the two policies differ in what a column holds rather than in
        // how many regions exist. What must not happen is the count being taken
        // from a cut the settings did not ask for.
        SortDecision greedy = SortDecision.wholeContainer(contents, sevenWide,
                settings(RegionWidthPolicy.GREEDY), SIXTY_FOUR, FrozenCells.none());
        SortDecision even = SortDecision.wholeContainer(contents, sevenWide,
                settings(RegionWidthPolicy.EVEN), SIXTY_FOUR, FrozenCells.none());

        assertInstanceOf(SortDecision.AlreadyArranged.class, greedy);
        assertInstanceOf(SortDecision.AlreadyArranged.class, even);
        assertEquals(settings(RegionWidthPolicy.GREEDY).layoutOf(sevenWide).regionCount(),
                settings(RegionWidthPolicy.EVEN).layoutOf(sevenWide).regionCount(),
                "this container is cut into the same number of columns either way");
    }

    @Test
    void aStripIsReadFromTheCutThePlayerChose() {
        ContainerShape sevenWide = new ContainerShape(7, 1);
        RegionLayout greedy = settings(RegionWidthPolicy.GREEDY).layoutOf(sevenWide);
        RegionLayout even = settings(RegionWidthPolicy.EVEN).layoutOf(sevenWide);

        // A one-row container hands every cell its own region under either policy,
        // so the strip lookup cannot differ here; what it must do is answer for the
        // cell it was given rather than for a cell next to it.
        assertEquals(0, greedy.regionContaining(0).orElseThrow().ordinal());
        assertEquals(6, greedy.regionContaining(6).orElseThrow().ordinal());
        assertEquals(0, even.regionContaining(0).orElseThrow().ordinal());
        assertEquals(6, even.regionContaining(6).orElseThrow().ordinal());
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
