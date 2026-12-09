package io.github.eykettle.bentosort.deposit;

import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.Region;
import io.github.eykettle.bentosort.plan.ContainerContents;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.GroupKey;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Finds room in occupied and free regions without moving any of their contents. */
public final class DepositPlanner {

    private DepositPlanner() {
    }

    /** Current contents and the room each actual slot has for the incoming stack. */
    public record Storage(ContainerShape shape, LayoutSettings settings, FrozenCells frozen,
            List<SlotState> cells, Map<StackKey, Integer> stackLimits, List<Integer> room) {

        public Storage {
            cells = List.copyOf(cells);
            stackLimits = Map.copyOf(stackLimits);
            room = List.copyOf(room);
            if (cells.size() != shape.cellCount() || cells.size() != room.size()) {
                throw new IllegalArgumentException("contents and capacity must cover the same grid");
            }
        }
    }

    public record Deposit(List<Integer> cells, int count) {

        public Deposit {
            cells = List.copyOf(cells);
        }
    }

    public static Optional<Deposit> plan(Storage storage, StackKey incoming, int count) {
        if (count < 1) {
            return Optional.empty();
        }
        var planner = storage.settings().plannerFor(storage.shape()).withFrozen(storage.frozen());
        var contents = ContainerContents.of(storage.cells(), storage.frozen(), storage.stackLimits()::get);
        // An arrival cannot promote the container to a tighter grouping.
        var level = planner.fittingLevel(contents).orElse(planner.compact().startingLevel());
        Optional<GroupKey> group = planner.groupKeyOf(incoming, level);
        if (group.isEmpty()) {
            return Optional.empty();
        }
        Map<StackKey, Optional<GroupKey>> groups = new HashMap<>();
        groups.put(incoming, group);
        List<Integer> refills = new ArrayList<>();
        List<Integer> sameGroupRoom = new ArrayList<>();
        List<Integer> claimedColumns = new ArrayList<>();
        List<Region> vacant = new ArrayList<>();
        for (Region region : storage.settings().layoutOf(storage.shape()).regions()) {
            List<StackKey> held = region.cellIndices().stream().map(storage.cells()::get)
                    .filter(SlotState::isOccupied).map(SlotState::item).toList();
            if (held.isEmpty()) {
                vacant.add(region);
            } else if (held.stream().allMatch(key -> group.equals(groups.computeIfAbsent(key,
                    stack -> planner.groupKeyOf(stack, level))))) {
                claimedColumns.add(region.column());
                for (int cell : region.cellIndices()) {
                    SlotState state = storage.cells().get(cell);
                    if (incoming.equals(state.item())) {
                        refills.add(cell);
                    } else if (!state.isOccupied()) {
                        sameGroupRoom.add(cell);
                    }
                }
            }
        }
        if (!claimedColumns.isEmpty()) {
            vacant.sort(Comparator.comparingInt((Region region) -> claimedColumns.stream()
                    .mapToInt(column -> Math.abs(column - region.column())).min().orElseThrow())
                    .thenComparingInt(Region::ordinal));
        }
        List<Integer> candidates = new ArrayList<>(refills);
        candidates.addAll(sameGroupRoom);
        for (Region region : vacant) {
            candidates.addAll(region.cellIndices());
        }
        return takeRoom(storage, candidates, count);
    }

    private static Optional<Deposit> takeRoom(Storage storage, List<Integer> candidates, int count) {
        List<Integer> targets = new ArrayList<>();
        int remaining = count;
        for (int cell : candidates) {
            int room = storage.room().get(cell);
            if (room > 0 && !storage.frozen().contains(cell)) {
                targets.add(cell);
                remaining -= Math.min(remaining, room);
                if (remaining == 0) {
                    break;
                }
            }
        }
        return targets.isEmpty() ? Optional.empty()
                : Optional.of(new Deposit(targets, count - remaining));
    }
}
