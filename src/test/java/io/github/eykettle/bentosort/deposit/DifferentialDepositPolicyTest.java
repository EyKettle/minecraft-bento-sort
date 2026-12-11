package io.github.eykettle.bentosort.deposit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class DifferentialDepositPolicyTest {
    private static final StackKey STONE = StackKey.parse("minecraft:stone");
    private record InputCase(DepositMode mode, boolean differential, boolean eligible, boolean capable) {}
    private static final Set<InputCase> CUSTOM_INPUTS = Set.of(
            new InputCase(DepositMode.ALWAYS, true, true, true),
            new InputCase(DepositMode.PERFORMANCE, true, true, true));
    private static final Map<DepositMode, List<DepositRoute>> LEGACY = Map.of(
            DepositMode.OFF, List.of(DepositRoute.VANILLA, DepositRoute.VANILLA),
            DepositMode.PERFORMANCE, List.of(DepositRoute.VANILLA, DepositRoute.SERVER),
            DepositMode.ALWAYS, List.of(DepositRoute.CLIENT, DepositRoute.SERVER));

    static Stream<Arguments> inputMatrix() {
        List<Arguments> cases = new ArrayList<>();
        for (DepositMode mode : DepositMode.values()) {
            for (int bits = 0; bits < 32; bits++) {
                boolean differential = (bits & 1) != 0;
                boolean always = (bits & 2) != 0;
                boolean eligible = (bits & 4) != 0;
                boolean capable = (bits & 8) != 0;
                boolean legacyPeer = (bits & 16) != 0;
                boolean expected = CUSTOM_INPUTS.contains(
                        new InputCase(mode, differential, eligible, capable));
                cases.add(Arguments.of(mode, differential, always, eligible, capable, legacyPeer, expected));
            }
        }
        return cases.stream();
    }

    @ParameterizedTest
    @MethodSource("inputMatrix")
    void onlyTheTwoExplicitOptInInputsTakeOver(DepositMode mode, boolean differential,
            boolean always, boolean eligible, boolean capable, boolean legacyPeer,
            boolean expected) {
        var result = DifferentialDepositPolicy.begin(mode,
                new DifferentialDepositPolicy.Options(differential, always), eligible, capable);
        assertEquals(expected, result.isPresent());
        if (!expected) {
            assertEquals(LEGACY.get(mode).get(legacyPeer ? 1 : 0),
                    DepositRoute.choose(mode, legacyPeer));
        }
    }

    private static WholeDepositPlanner.Input input(LayoutConfig config, int incoming, int firstLimit) {
        List<SlotState> cells = new ArrayList<>(Collections.nCopies(27, new SlotState(STONE, 64)));
        cells.set(0, new SlotState(STONE, 63));
        List<WholeDepositPlanner.SlotPolicy> slots = new ArrayList<>(Collections.nCopies(27,
                new WholeDepositPlanner.SlotPolicy(true, true, key -> 64)));
        slots.set(0, new WholeDepositPlanner.SlotPolicy(true, true, key -> firstLimit));
        return new WholeDepositPlanner.Input(new ContainerShape(9, 3),
                config.toSettings(item -> Set.of(), ItemGroups.NONE), FrozenCells.none(), cells,
                incoming == 0 ? SlotState.EMPTY : new SlotState(STONE, incoming),
                Map.of(STONE, 64), slots, key -> false);
    }

    private static WholeDepositPlanner.Result.Capacity capacity() {
        var result = assertInstanceOf(WholeDepositPlanner.Result.Capacity.class,
                WholeDepositPlanner.plan(input(LayoutConfig.defaults(), 64, 64)));
        assertEquals(10, result.neededRegions());
        assertEquals(9, result.availableRegions());
        return result;
    }

    private static WholeDepositPlanner.Result.Ready ready() {
        var result = assertInstanceOf(WholeDepositPlanner.Result.Ready.class,
                WholeDepositPlanner.plan(input(LayoutConfig.defaults(), 1, 64)));
        assertEquals(1, result.plan().changes().size());
        assertEquals(new SlotState(STONE, 64), result.plan().target().at(0));
        return result;
    }

    private static DifferentialDepositPolicy.Attempt attempt(DepositMode mode, boolean always) {
        return DifferentialDepositPolicy.begin(mode,
                new DifferentialDepositPolicy.Options(true, always), true, true).orElseThrow();
    }

    private static final class RecordingActions implements DifferentialDepositPolicy.Actions {
        private final Runnable original;
        private final List<String> events = new ArrayList<>();
        private WholeDepositPlanner.Plan submitted;
        private WholeDepositPlanner.Result.Capacity capacity;
        private WholeDepositPlanner.Result refused;
        private String failOn;

        private RecordingActions(Runnable original) {
            this.original = original;
        }

        private void record(String event) {
            events.add(event);
            if (event.equals(failOn)) {
                throw new IllegalStateException("controlled action failure");
            }
        }

        @Override
        public void submit(WholeDepositPlanner.Plan plan) {
            submitted = plan;
            record("submit");
        }

        @Override
        public void capacity(WholeDepositPlanner.Result.Capacity result) {
            capacity = result;
            record("capacity");
        }

        @Override
        public void original() {
            record("original");
            original.run();
        }

        @Override
        public void refuse(WholeDepositPlanner.Result result) {
            refused = result;
            record("refuse");
        }
    }

    @ParameterizedTest
    @EnumSource(value = DepositMode.class, names = {"ALWAYS", "PERFORMANCE"})
    void capacityWithOneUnitOfOriginalRoomOnlyNotifiesByDefault(DepositMode mode) {
        WholeDepositPlanner.Input input = input(LayoutConfig.defaults(), 64, 64);
        List<SlotState> before = List.copyOf(input.cells());
        var result = assertInstanceOf(WholeDepositPlanner.Result.Capacity.class,
                WholeDepositPlanner.plan(input));
        assertEquals(10, result.neededRegions());
        assertEquals(9, result.availableRegions());
        assertEquals(1, 64 - input.cells().getFirst().count());
        AtomicInteger original = new AtomicInteger();
        RecordingActions actions = new RecordingActions(original::incrementAndGet);
        attempt(mode, false).complete(result, actions);
        assertEquals(List.of("capacity"), actions.events);
        assertSame(result, actions.capacity);
        assertEquals(0, original.get());
        assertEquals(before, input.cells());
        assertEquals(new SlotState(STONE, 64), input.incoming());
    }

    @ParameterizedTest
    @EnumSource(value = DepositMode.class, names = {"ALWAYS", "PERFORMANCE"})
    void alwaysDepositHandsBackExactlyTheOriginalCallbackWithoutOtherActions(DepositMode mode) {
        AtomicInteger original = new AtomicInteger();
        RecordingActions actions = new RecordingActions(original::incrementAndGet);
        attempt(mode, true).complete(capacity(), actions);
        assertEquals(List.of("original"), actions.events);
        assertEquals(1, original.get());
        assertTrue(actions.capacity == null && actions.submitted == null && actions.refused == null);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void repeatedCapacityCompletesTheSameInputOnlyOnce(boolean always) {
        AtomicInteger original = new AtomicInteger();
        RecordingActions actions = new RecordingActions(original::incrementAndGet);
        var attempt = attempt(DepositMode.ALWAYS, always);
        var result = capacity();
        attempt.complete(result, actions);
        attempt.complete(result, actions);
        attempt.cancel();
        attempt.complete(result, actions);
        assertEquals(List.of(always ? "original" : "capacity"), actions.events);
        assertEquals(always ? 1 : 0, original.get());
    }

    @Test
    void aReadyInputKeepsItsPlanAndCannotFallBackAfterASecondOutcome() {
        RecordingActions actions = new RecordingActions(() -> { throw new AssertionError("not original"); });
        var result = ready();
        var attempt = attempt(DepositMode.ALWAYS, true);
        attempt.complete(result, actions);
        attempt.complete(capacity(), actions);
        attempt.cancel();
        attempt.complete(result, actions);
        assertEquals(List.of("submit"), actions.events);
        assertSame(result.plan(), actions.submitted);
    }

    static Stream<WholeDepositPlanner.Result> nonCapacityResults() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"resolvers\":[\"table\"],"
                + "\"families\":[{\"id\":\"iron\",\"members\":[\"iron_ingot\"]}]}");
        assertTrue(parsed.isClean(), parsed.problems().toString());
        return Stream.of(
                assertInstanceOf(WholeDepositPlanner.Result.Empty.class,
                        WholeDepositPlanner.plan(input(LayoutConfig.defaults(), 0, 64))),
                assertInstanceOf(WholeDepositPlanner.Result.Unresolved.class,
                        WholeDepositPlanner.plan(input(parsed.config(), 1, 64))),
                assertInstanceOf(WholeDepositPlanner.Result.Refused.class,
                        WholeDepositPlanner.plan(input(LayoutConfig.defaults(), 1, 0))));
    }

    @ParameterizedTest
    @MethodSource("nonCapacityResults")
    void noNonCapacityResultEnablesTheOriginalTransfer(WholeDepositPlanner.Result result) {
        AtomicInteger original = new AtomicInteger();
        RecordingActions actions = new RecordingActions(original::incrementAndGet);
        var attempt = attempt(DepositMode.PERFORMANCE, true);
        attempt.complete(result, actions);
        attempt.complete(capacity(), actions);
        assertEquals(List.of("refuse"), actions.events);
        assertSame(result, actions.refused);
        assertEquals(0, original.get());
    }

    @Test
    void cancellingAnUnknownOrStaleInputNeverProducesAFallback() {
        RecordingActions actions = new RecordingActions(() -> { throw new AssertionError("not original"); });
        var attempt = attempt(DepositMode.ALWAYS, true);
        attempt.cancel();
        attempt.cancel();
        attempt.complete(capacity(), actions);
        attempt.complete(ready(), actions);
        assertTrue(actions.events.isEmpty());
    }

    @Test
    void separateInputsEachReceiveOneDisposition() {
        AtomicInteger original = new AtomicInteger();
        RecordingActions actions = new RecordingActions(original::incrementAndGet);
        attempt(DepositMode.ALWAYS, true).complete(capacity(), actions);
        attempt(DepositMode.ALWAYS, true).complete(capacity(), actions);
        assertEquals(List.of("original", "original"), actions.events);
        assertEquals(2, original.get());
    }

    @Test
    void eachInputCapturesItsOwnAlwaysDepositSetting() {
        RecordingActions actions = new RecordingActions(() -> {});
        var first = attempt(DepositMode.ALWAYS, false);
        var second = attempt(DepositMode.ALWAYS, true);
        first.complete(capacity(), actions);
        second.complete(capacity(), actions);
        assertEquals(List.of("capacity", "original"), actions.events);
    }

    @Test
    void anUnknownSubmissionResultCannotBeRetriedAsVanilla() {
        RecordingActions actions = new RecordingActions(() -> { throw new AssertionError("not original"); });
        actions.failOn = "submit";
        var attempt = attempt(DepositMode.ALWAYS, true);
        assertThrows(IllegalStateException.class, () -> attempt.complete(ready(), actions));
        attempt.complete(capacity(), actions);
        assertEquals(List.of("submit"), actions.events);
    }

    @Test
    void anOriginalCallbackFailureStillDoesNotCauseAnotherTransfer() {
        AtomicInteger original = new AtomicInteger();
        RecordingActions actions = new RecordingActions(() -> {
            original.incrementAndGet();
            throw new IllegalStateException("controlled original failure");
        });
        var attempt = attempt(DepositMode.ALWAYS, true);
        assertThrows(IllegalStateException.class, () -> attempt.complete(capacity(), actions));
        attempt.complete(capacity(), actions);
        assertEquals(List.of("original"), actions.events);
        assertEquals(1, original.get());
    }
}
