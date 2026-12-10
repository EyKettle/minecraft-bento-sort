package io.github.eykettle.bentosort.deposit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class DepositFactsTest {

    private static final StackKey STONE = StackKey.parse("stone");
    private static final StackKey IRON = StackKey.parse("iron_ingot");
    private static final StackKey COAL = StackKey.parse("coal");
    private static final StackKey BUNDLE = StackKey.parse("bundle");

    private static List<SlotState> cells() {
        return new ArrayList<>(Collections.nCopies(27, SlotState.EMPTY));
    }

    private static LayoutSettings limitedSettings() {
        var parsed = LayoutConfig.parse("""
                {"resolvers":["table"],"families":[
                    {"id":"iron","members":["iron_ingot"]}]}
                """);
        assertTrue(parsed.isClean(), parsed.problems().toString());
        return parsed.config().toSettings(item -> Set.of(), ItemGroups.NONE);
    }

    private static DepositPlanner.Storage storage(List<SlotState> cells,
            LayoutSettings settings, FrozenCells frozen, StackKey incoming) {
        Map<StackKey, Integer> limits = new HashMap<>();
        limits.put(incoming, 64);
        List<Integer> room = new ArrayList<>();
        for (SlotState cell : cells) {
            int limit = cell.isOccupied() && cell.item().equals(BUNDLE) ? 1 : 64;
            if (cell.isOccupied()) {
                limits.put(cell.item(), limit);
            }
            room.add(limit - cell.count());
        }
        return new DepositPlanner.Storage(new ContainerShape(9, 3), settings, frozen,
                cells, limits, room);
    }

    @Test
    void refillClassificationReadsOnceAndTheNextDepositSeesUpdatedTags() {
        AtomicInteger reads = new AtomicInteger();
        AtomicReference<Set<String>> live = new AtomicReference<>(Set.of());
        LayoutSettings settings = LayoutConfig.defaults().toSettings(item -> {
            reads.incrementAndGet();
            return live.get();
        }, ItemGroups.NONE);
        List<SlotState> cells = cells();
        cells.set(0, new SlotState(STONE, 63));
        List<SlotState> before = List.copyOf(cells);
        var storage = storage(cells, settings, FrozenCells.none(), STONE);

        assertEquals(List.of(0), DepositPlanner.plan(storage, STONE, 1).orElseThrow().cells());
        assertEquals(1, reads.get());
        live.set(Set.of("c:ingots/changed"));
        assertEquals(List.of(0), DepositPlanner.plan(storage, STONE, 1).orElseThrow().cells());
        assertEquals(2, reads.get());
        assertEquals(before, cells);
    }

    @Test
    void anUnmatchedArrivalGetsNoCustomDestination() {
        List<SlotState> cells = cells();
        cells.set(0, new SlotState(IRON, 1));
        List<SlotState> before = List.copyOf(cells);

        assertTrue(DepositPlanner.plan(storage(cells, limitedSettings(), FrozenCells.none(), COAL),
                COAL, 1).isEmpty());
        assertEquals(before, cells);
    }

    @Test
    void unmatchedMovableContentsDoNotUseAnInventedCapacityLevel() {
        List<SlotState> cells = cells();
        cells.set(0, new SlotState(COAL, 1));
        List<SlotState> before = List.copyOf(cells);

        assertTrue(DepositPlanner.plan(storage(cells, limitedSettings(), FrozenCells.none(), IRON),
                IRON, 1).isEmpty());
        assertEquals(before, cells);
    }

    @Test
    void anUnmatchedFrozenOccupantStillOwnsItsPhysicalRegion() {
        List<SlotState> cells = cells();
        cells.set(0, new SlotState(BUNDLE, 1));
        List<SlotState> before = List.copyOf(cells);
        var storage = storage(cells, limitedSettings(), FrozenCells.at(List.of(0)), IRON);

        assertEquals(List.of(9), DepositPlanner.plan(storage, IRON, 1).orElseThrow().cells());
        assertEquals(before, cells);
    }
}
