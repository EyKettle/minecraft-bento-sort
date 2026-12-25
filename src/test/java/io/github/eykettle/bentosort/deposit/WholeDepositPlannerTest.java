package io.github.eykettle.bentosort.deposit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.deposit.WholeDepositPlanner.Input;
import io.github.eykettle.bentosort.deposit.WholeDepositPlanner.Plan;
import io.github.eykettle.bentosort.deposit.WholeDepositPlanner.Reason;
import io.github.eykettle.bentosort.deposit.WholeDepositPlanner.Result;
import io.github.eykettle.bentosort.deposit.WholeDepositPlanner.SlotPolicy;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.ItemStackSpec;
import io.github.eykettle.bentosort.plan.LayoutPlanner;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import io.github.eykettle.bentosort.plan.SortDecision;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WholeDepositPlannerTest {

    private static final ContainerShape CHEST = new ContainerShape(9, 3);
    private static final StackKey STONE = StackKey.parse("minecraft:stone");
    private static final StackKey BRICKS = StackKey.parse("minecraft:stone_bricks");
    private static final StackKey IRON = StackKey.parse("minecraft:iron_ingot");
    private static final StackKey GOLD = StackKey.parse("minecraft:gold_ingot");
    private static final StackKey COAL = StackKey.parse("minecraft:coal");
    private static final StackKey DIRT = StackKey.parse("minecraft:dirt");
    private static final StackKey LOCKED = StackKey.parse("probe:locked_storage");

    @Test
    void alignedRefillChangesOnlyOneCellAndConsumesTheCompleteSource() {
        var before = empty(CHEST);
        before.set(0, new SlotState(IRON, 63));
        Input input = input(CHEST, before, new SlotState(IRON, 1));

        Plan plan = ready(input);

        assertEquals(List.of(new WholeDepositPlanner.Change(0, new SlotState(IRON, 63),
                new SlotState(IRON, 64))), plan.changes());
        assertEquals(new SlotState(IRON, 64), plan.target().at(0));
        assertEquals(new SlotState(IRON, 63), before.get(0));
        assertPlan(input, plan);
    }

    @Test
    void aFullChestReclaimsTwoHalfStacksUnderTheSameAllowedFamilyRule() {
        var before = fullStone();
        before.set(0, new SlotState(STONE, 32));
        before.set(1, new SlotState(STONE, 32));
        Input input = input(CHEST, before, new SlotState(BRICKS, 64),
                settings(LayoutConfig.defaults().withCompact(CompactMode.FAMILY)),
                FrozenCells.none(), slots(CHEST), key -> false);

        Plan plan = ready(input);

        assertEquals(26, plan.target().cells().stream().filter(cell -> STONE.equals(cell.item())).count());
        assertEquals(new SlotState(BRICKS, 64), plan.target().at(26));
        assertTrue(plan.target().cells().stream().allMatch(cell -> cell.count() == 64));
        var old = new DepositPlanner.Storage(CHEST, input.settings(), input.frozen(), before,
                input.stackLimits(), Collections.nCopies(27, 0));
        assertTrue(DepositPlanner.plan(old, BRICKS, 64).isEmpty());
        assertPlan(input, plan);
    }

    @Test
    void genuineWholeArrivalOverflowHasNoPartialPlan() {
        Input input = input(CHEST, fullStone(), new SlotState(BRICKS, 64),
                settings(LayoutConfig.defaults().withCompact(CompactMode.FAMILY)),
                FrozenCells.none(), slots(CHEST), key -> false);

        Result result = WholeDepositPlanner.plan(input);

        assertEquals(new Result.Capacity(10, 9), result);
        assertEquals(new SlotState(BRICKS, 64), input.incoming());
        assertTrue(input.cells().stream().allMatch(cell -> cell.equals(new SlotState(STONE, 64))));
    }

    @Test
    void oneVanillaRefillUnitDoesNotPermitAPartialSixtyFourUnitArrival() {
        var before = fullStone();
        before.set(0, new SlotState(STONE, 63));
        Input input = input(CHEST, before, new SlotState(STONE, 64));

        assertEquals(new Result.Capacity(10, 9), WholeDepositPlanner.plan(input));
        assertEquals(new SlotState(STONE, 63), before.get(0));
        assertEquals(new SlotState(STONE, 64), input.incoming());
    }

    @ParameterizedTest
    @ValueSource(ints = {3, 6})
    void scatteredChestMatchesTheOriginalWholeTargetAndKeepsFrozenContents(int height) {
        var shape = new ContainerShape(9, height);
        var before = empty(shape);
        before.set(0, new SlotState(DIRT, 25));
        before.set(6, new SlotState(STONE, 64));
        before.set(7, new SlotState(COAL, 12));
        before.set(13, new SlotState(IRON, 33));
        before.set(24, new SlotState(GOLD, 7));
        before.set(5, new SlotState(LOCKED, 1));
        var frozen = new ArrayList<>(List.of(5));
        if (height == 6) {
            before.set(37, new SlotState(LOCKED, 1));
            frozen.add(37);
        }
        var rules = slots(shape);
        for (int index : frozen) {
            rules.set(index, new SlotPolicy(true, false, key -> {
                throw new AssertionError("unchanged frozen slot permission was consulted");
            }));
        }
        Input input = input(shape, before, new SlotState(IRON, 17),
                settings(LayoutConfig.defaults()), FrozenCells.at(frozen), rules, key -> false);

        Plan plan = ready(input);

        assertEquals(Set.copyOf(frozen), Set.copyOf(plan.protectedAfter().indices()));
        for (int index : frozen) {
            assertEquals(new SlotState(LOCKED, 1), plan.target().at(index));
        }
        assertPlan(input, plan);
    }

    @Test
    void differentModelVariantsRemainDifferentKindsWhenOneIsRefilled() {
        StackKey a = new StackKey(STONE.item(), "A");
        StackKey b = new StackKey(STONE.item(), "B");
        var before = empty(CHEST);
        before.set(6, new SlotState(a, 32));
        before.set(18, new SlotState(b, 32));
        Input input = input(CHEST, before, new SlotState(a, 32));

        Plan plan = ready(input);

        // Cell 18 precedes cell 6 in the chest's vertical fill order.
        assertEquals(new SlotState(b, 32), plan.target().at(0));
        assertEquals(new SlotState(a, 64), plan.target().at(9));
        assertEquals(2, plan.target().occupiedCellCount());
        assertPlan(input, plan);
    }

    @Test
    void refillingAnArrangedVariantDoesNotRotateOtherColumns() {
        var before = empty(CHEST);
        for (int cell : List.of(0, 9, 18, 3)) {
            before.set(cell, new SlotState(new StackKey(STONE.item(), "name=" + cell), 1));
        }
        var incoming = before.get(9);
        Input input = input(CHEST, before, incoming);

        Plan plan = ready(input);

        assertEquals(List.of(new WholeDepositPlanner.Change(9, incoming,
                new SlotState(incoming.item(), 2))), plan.changes());
        assertPlan(input, plan);
    }

    @Test
    void aNewVariantFollowsTheFoldedFamilyAroundAFrozenCell() {
        var before = empty(CHEST);
        before.set(0, new SlotState(LOCKED, 1));
        // Ten variants require family grouping in a chest with nine regions.
        for (int cell : List.of(1, 2, 9, 10, 11, 18, 19, 20, 3, 4)) {
            before.set(cell, new SlotState(new StackKey(STONE.item(), "name=" + cell), 1));
        }
        var incoming = new SlotState(new StackKey(STONE.item(), "new"), 1);
        Input input = input(CHEST, before, incoming, settings(LayoutConfig.defaults()),
                FrozenCells.at(List.of(0)), slots(CHEST), key -> false);

        Plan plan = ready(input);

        assertEquals(List.of(new WholeDepositPlanner.Change(5, SlotState.EMPTY, incoming)),
                plan.changes());
        assertInstanceOf(SortDecision.AlreadyArranged.class, SortDecision.wholeContainer(
                plan.target().cells(), CHEST, input.settings(), input.stackLimits()::get, input.frozen()));
        assertPlan(input, plan);
    }

    @ParameterizedTest
    @CsvSource({"bundle,0", "shulker_box,9"})
    void guardedIncomingStorageIsProtectedOnlyAtItsActualWholeTarget(String path, int landing) {
        StackKey incoming = StackKey.parse("minecraft:" + path);
        var before = empty(CHEST);
        before.set(0, new SlotState(IRON, 64));
        before.set(5, new SlotState(LOCKED, 1));
        Input input = input(CHEST, before, new SlotState(incoming, 1),
                settings(LayoutConfig.defaults()), FrozenCells.at(List.of(5)), slots(CHEST),
                key -> key.equals(incoming));

        Plan plan = ready(input);

        assertEquals(new SlotState(incoming, 1), plan.target().at(landing));
        assertEquals(Set.of(5, landing), Set.copyOf(plan.protectedAfter().indices()));
        assertEquals(new SlotState(LOCKED, 1), plan.target().at(5));
        assertEquals(new SlotState(IRON, 64), before.get(0));
        assertPlan(input, plan);
    }

    @Test
    void callerPolicyOffDoesNotAddArrivalProtection() {
        var before = empty(CHEST);
        before.set(5, new SlotState(LOCKED, 1));
        StackKey bundle = StackKey.parse("minecraft:bundle");
        Input input = input(CHEST, before, new SlotState(bundle, 1),
                settings(LayoutConfig.defaults()), FrozenCells.at(List.of(5)), slots(CHEST),
                key -> false);

        Plan plan = ready(input);

        assertEquals(new SlotState(bundle, 1), plan.target().at(0));
        assertEquals(Set.of(5), Set.copyOf(plan.protectedAfter().indices()));
        assertPlan(input, plan);
    }

    @Test
    void unmatchedIncomingContentsAreNotACapacityFailure() {
        Input input = input(CHEST, empty(CHEST), new SlotState(COAL, 1), limited(),
                FrozenCells.none(), slots(CHEST), key -> false);

        assertEquals(new Result.Unresolved(List.of(COAL.item())), WholeDepositPlanner.plan(input));
        assertTrue(input.cells().stream().noneMatch(SlotState::isOccupied));
    }

    @Test
    void anUnmatchedFrozenOccupantIsStillPartOfTheFullReadAndCargo() {
        var before = empty(CHEST);
        before.set(5, new SlotState(LOCKED, 1));
        Input input = input(CHEST, before, new SlotState(IRON, 1), limited(),
                FrozenCells.at(List.of(5)), slots(CHEST), key -> false);

        Plan plan = ready(input);

        assertEquals(new SlotState(LOCKED, 1), plan.storageBefore().get(5));
        assertEquals(new SlotState(LOCKED, 1), plan.target().at(5));
        assertEquals(new SlotState(IRON, 1), plan.target().at(0));
        assertPlan(input, plan);
    }

    @Test
    void unknownSlotSemanticsCannotBecomeCapacityEvenInAFullChest() {
        var rules = slots(CHEST);
        rules.set(23, new SlotPolicy(false, true, key -> 64));
        Input input = input(CHEST, fullStone(), new SlotState(BRICKS, 64),
                settings(LayoutConfig.defaults()), FrozenCells.none(), rules, key -> false);

        assertEquals(new Result.Refused(Reason.UNSUPPORTED_SLOT), WholeDepositPlanner.plan(input));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4})
    void malformedInputsHaveNoTargetAndAreNotCapacity(int problem) {
        var before = empty(CHEST);
        var rules = slots(CHEST);
        SlotState source = new SlotState(IRON, 1);
        FrozenCells frozen = FrozenCells.none();
        Map<StackKey, Integer> limits = new HashMap<>(Map.of(IRON, 64));
        switch (problem) {
            case 0 -> before.removeLast();
            case 1 -> rules.removeLast();
            case 2 -> frozen = FrozenCells.at(List.of(27));
            case 3 -> limits.clear();
            case 4 -> source = new SlotState(IRON, 65);
            default -> throw new AssertionError(problem);
        }
        Input input = new Input(CHEST, settings(LayoutConfig.defaults()), frozen, before, source,
                limits, rules, key -> false);

        assertEquals(new Result.Refused(Reason.INVALID_INPUT), WholeDepositPlanner.plan(input));
        assertTrue(before.stream().noneMatch(SlotState::isOccupied));
    }

    @Test
    void deniedPickupRefusesTheTargetInsteadOfEnablingCapacityFallback() {
        var before = empty(CHEST);
        before.set(0, new SlotState(IRON, 63));
        var rules = slots(CHEST);
        rules.set(0, new SlotPolicy(true, false, key -> 64));
        Input input = input(CHEST, before, new SlotState(IRON, 1),
                settings(LayoutConfig.defaults()), FrozenCells.none(), rules, key -> false);

        assertEquals(new Result.Refused(Reason.ILLEGAL_TARGET), WholeDepositPlanner.plan(input));
        assertEquals(new SlotState(IRON, 63), before.get(0));
    }

    @Test
    void deniedTargetCountRefusesTheTargetInsteadOfEnablingCapacityFallback() {
        var rules = slots(CHEST);
        rules.set(0, new SlotPolicy(true, true, key -> 0));
        Input input = input(CHEST, empty(CHEST), new SlotState(IRON, 1),
                settings(LayoutConfig.defaults()), FrozenCells.none(), rules, key -> false);

        assertEquals(new Result.Refused(Reason.ILLEGAL_TARGET), WholeDepositPlanner.plan(input));
        assertTrue(input.cells().stream().noneMatch(SlotState::isOccupied));
    }

    @Test
    void unchangedSlotsDoNotNeedTakeOrPlacePermission() {
        var before = empty(CHEST);
        before.set(0, new SlotState(IRON, 63));
        var rules = slots(CHEST);
        for (int cell = 1; cell < 27; cell++) {
            rules.set(cell, new SlotPolicy(true, false, key -> {
                throw new AssertionError("unchanged slot permission was consulted");
            }));
        }
        Input input = input(CHEST, before, new SlotState(IRON, 1),
                settings(LayoutConfig.defaults()), FrozenCells.none(), rules, key -> false);

        Plan plan = ready(input);

        assertEquals(List.of(0), plan.changes().stream().map(WholeDepositPlanner.Change::cell).toList());
        assertPlan(input, plan);
    }

    @Test
    void emptySourceDoesNotEvaluateArrivalOrSlotPolicies() {
        var rules = slots(CHEST);
        rules.replaceAll(rule -> new SlotPolicy(true, false, key -> {
            throw new AssertionError("empty source should not create a target");
        }));
        Input input = input(CHEST, empty(CHEST), SlotState.EMPTY,
                settings(LayoutConfig.defaults()), FrozenCells.none(), rules, key -> {
                    throw new AssertionError("empty source has no arrival kind");
                });

        assertEquals(new Result.Empty(), WholeDepositPlanner.plan(input));
    }

    @Test
    void inputCopiesTheCallerCollectionsBeforePlanning() {
        var before = empty(CHEST);
        var rules = slots(CHEST);
        var limits = new HashMap<>(Map.of(IRON, 64));
        Input input = new Input(CHEST, settings(LayoutConfig.defaults()), FrozenCells.none(), before,
                new SlotState(IRON, 1), limits, rules, key -> false);
        before.set(0, new SlotState(GOLD, 64));
        rules.clear();
        limits.clear();

        Plan plan = ready(input);

        assertEquals(SlotState.EMPTY, plan.storageBefore().get(0));
        assertEquals(new SlotState(IRON, 1), plan.target().at(0));
        assertEquals(new SlotState(GOLD, 64), before.get(0));
        assertPlan(input, plan);
    }

    @Test
    void readyResultExposesOnlyReadOnlySnapshotsAndChanges() {
        Input input = input(CHEST, empty(CHEST), new SlotState(IRON, 1));
        Plan plan = ready(input);

        assertThrows(UnsupportedOperationException.class, () -> plan.storageBefore().clear());
        assertThrows(UnsupportedOperationException.class, () -> plan.target().cells().clear());
        assertThrows(UnsupportedOperationException.class, () -> plan.changes().clear());
        assertThrows(UnsupportedOperationException.class, () -> input.slots().clear());
        assertThrows(UnsupportedOperationException.class, () -> input.stackLimits().clear());
        assertPlan(input, plan);
    }

    @Test
    void fullyFrozenStorageHasZeroAvailableRegions() {
        var frozen = new ArrayList<Integer>();
        for (int cell = 0; cell < 27; cell++) {
            frozen.add(cell);
        }
        Input input = input(CHEST, fullStone(), new SlotState(IRON, 1),
                settings(LayoutConfig.defaults()), FrozenCells.at(frozen), slots(CHEST), key -> false);

        assertEquals(new Result.Capacity(1, 0), WholeDepositPlanner.plan(input));
    }

    @Test
    void singleRowUsesTheExistingOneDimensionalTarget() {
        var shape = new ContainerShape(5, 1);
        var before = empty(shape);
        before.set(4, new SlotState(GOLD, 1));
        Input input = input(shape, before, new SlotState(IRON, 1));

        Plan plan = ready(input);

        assertEquals(new SlotState(GOLD, 1), plan.target().at(0));
        assertEquals(new SlotState(IRON, 1), plan.target().at(1));
        assertPlan(input, plan);
    }

    @Test
    void configuredEvenRegionsAndFrozenRemainderUseTheOriginalWholeTarget() {
        var shape = new ContainerShape(7, 2);
        var before = empty(shape);
        before.set(6, new SlotState(GOLD, 12));
        before.set(10, new SlotState(COAL, 7));
        before.set(13, new SlotState(LOCKED, 1));
        Input input = input(shape, before, new SlotState(IRON, 2),
                settings(LayoutConfig.defaults().withWidthPolicy(RegionWidthPolicy.EVEN)),
                FrozenCells.at(List.of(13)), slots(shape), key -> false);

        Plan plan = ready(input);

        assertEquals(new SlotState(LOCKED, 1), plan.target().at(13));
        assertPlan(input, plan);
    }

    private static Plan ready(Input input) {
        return assertInstanceOf(Result.Ready.class, WholeDepositPlanner.plan(input)).plan();
    }

    private static void assertPlan(Input input, Plan plan) {
        assertEquals(input.cells(), plan.storageBefore());
        assertEquals(input.incoming(), plan.sourceBefore());
        assertEquals(SlotState.EMPTY, plan.sourceAfter());
        assertEquals(input.shape().cellCount(), plan.target().cells().size());
        assertEquals(cargo(input.cells(), input.incoming()), cargo(plan.target().cells(), SlotState.EMPTY));
        assertEquals(reference(input).cells(), plan.target().cells());
        var replay = new ArrayList<>(plan.storageBefore());
        var changed = new ArrayList<Integer>();
        for (WholeDepositPlanner.Change change : plan.changes()) {
            assertEquals(replay.get(change.cell()), change.before());
            assertFalse(change.before().equals(change.after()));
            assertFalse(input.frozen().contains(change.cell()));
            replay.set(change.cell(), change.after());
            changed.add(change.cell());
        }
        assertEquals(Set.copyOf(changed).size(), changed.size());
        assertEquals(plan.target().cells(), replay);
        for (int cell : input.frozen().indices()) {
            assertEquals(input.cells().get(cell), plan.target().at(cell));
        }
    }

    private static SlotTarget reference(Input input) {
        var counts = new LinkedHashMap<StackKey, Integer>();
        for (var region : input.settings().layoutOf(input.shape()).regions()) {
            for (int cell : region.cellIndices()) {
                SlotState state = input.cells().get(cell);
                if (state.isOccupied() && !input.frozen().contains(cell)) {
                    counts.merge(state.item(), state.count(), Integer::sum);
                }
            }
        }
        counts.merge(input.incoming().item(), input.incoming().count(), Integer::sum);
        var quantities = new ArrayList<ItemStackSpec>();
        counts.forEach((key, count) -> quantities.add(new ItemStackSpec(key, count,
                input.stackLimits().get(key))));
        var layout = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                input.settings().plannerFor(input.shape()).withFrozen(input.frozen()).arrange(quantities));
        assertFalse(layout.overflowed());
        return SlotTarget.from(layout.placement(), input.cells(), input.frozen());
    }

    private static Map<StackKey, Long> cargo(List<SlotState> storage, SlotState source) {
        var counts = new HashMap<StackKey, Long>();
        for (SlotState state : storage) {
            if (state.isOccupied()) {
                counts.merge(state.item(), (long) state.count(), Long::sum);
            }
        }
        if (source.isOccupied()) {
            counts.merge(source.item(), (long) source.count(), Long::sum);
        }
        return counts;
    }

    private static Input input(ContainerShape shape, List<SlotState> cells, SlotState source) {
        return input(shape, cells, source, settings(LayoutConfig.defaults()), FrozenCells.none(),
                slots(shape), key -> false);
    }

    private static Input input(ContainerShape shape, List<SlotState> cells, SlotState source,
            LayoutSettings settings, FrozenCells frozen, List<SlotPolicy> rules,
            Predicate<StackKey> protect) {
        var limits = new HashMap<StackKey, Integer>();
        for (SlotState state : cells) {
            if (state.isOccupied()) {
                limits.put(state.item(), limit(state.item()));
            }
        }
        if (source.isOccupied()) {
            limits.put(source.item(), limit(source.item()));
        }
        return new Input(shape, settings, frozen, cells, source, limits, rules, protect);
    }

    private static LayoutSettings settings(LayoutConfig config) {
        return config.toSettings(item -> Set.of(), ItemGroups.NONE);
    }

    private static LayoutSettings limited() {
        var parsed = LayoutConfig.parse("""
                {"resolvers":["table"],"families":[
                    {"id":"iron","members":["iron_ingot"]}]}
                """);
        assertTrue(parsed.isClean(), parsed.problems().toString());
        assertEquals(1, parsed.config().families().size());
        assertEquals(List.of("iron_ingot"), parsed.config().families().getFirst().writtenOrder());
        return settings(parsed.config());
    }

    private static int limit(StackKey key) {
        return Set.of("bundle", "shulker_box").contains(key.item().path()) ? 1 : 64;
    }

    private static ArrayList<SlotPolicy> slots(ContainerShape shape) {
        return new ArrayList<>(Collections.nCopies(shape.cellCount(), new SlotPolicy(true, true, key -> 64)));
    }

    private static ArrayList<SlotState> empty(ContainerShape shape) {
        return new ArrayList<>(Collections.nCopies(shape.cellCount(), SlotState.EMPTY));
    }

    private static ArrayList<SlotState> fullStone() {
        return new ArrayList<>(Collections.nCopies(27, new SlotState(STONE, 64)));
    }
}
