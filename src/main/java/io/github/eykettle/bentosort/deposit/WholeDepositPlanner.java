package io.github.eykettle.bentosort.deposit;

import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.ContainerContents;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.LayoutPlanner;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** The canonical whole-box result of accepting one complete incoming stack. */
public final class WholeDepositPlanner {

    private WholeDepositPlanner() {
    }

    /** Known slot semantics and the maximum allowed count of a particular kind; zero refuses it. */
    public record SlotPolicy(boolean known, boolean mayPickup, ToIntFunction<StackKey> maximum) {
        public SlotPolicy {
            Objects.requireNonNull(maximum, "maximum");
        }
    }

    /** All storage reads belong to one operation; the source is not another storage cell. */
    public record Input(ContainerShape shape, LayoutSettings settings, FrozenCells frozen,
            List<SlotState> cells, SlotState incoming, Map<StackKey, Integer> stackLimits,
            List<SlotPolicy> slots, Predicate<StackKey> protectArrival) {
        public Input {
            Objects.requireNonNull(shape, "shape");
            Objects.requireNonNull(settings, "settings");
            Objects.requireNonNull(frozen, "frozen");
            Objects.requireNonNull(incoming, "incoming");
            Objects.requireNonNull(protectArrival, "protectArrival");
            cells = List.copyOf(cells);
            stackLimits = Map.copyOf(stackLimits);
            slots = List.copyOf(slots);
        }
    }

    public sealed interface Result {
        record Empty() implements Result {}

        record Ready(Plan plan) implements Result {
            public Ready {
                Objects.requireNonNull(plan, "plan");
            }
        }

        record Capacity(int neededRegions, int availableRegions) implements Result {
            public Capacity {
                if (neededRegions < 0 || availableRegions < 0) {
                    throw new IllegalArgumentException("capacity counts cannot be negative");
                }
            }
        }

        record Unresolved(List<ItemId> items) implements Result {
            public Unresolved {
                items = List.copyOf(items);
                if (items.isEmpty()) {
                    throw new IllegalArgumentException("unresolved contents need an item");
                }
            }
        }

        record Refused(Reason reason) implements Result {
            public Refused {
                Objects.requireNonNull(reason, "reason");
            }
        }
    }

    public enum Reason {
        INVALID_INPUT,
        UNSUPPORTED_SLOT,
        ILLEGAL_TARGET,
        INCONSISTENT_TARGET
    }

    /** A changed storage cell, not a request to create an arbitrary item. */
    public record Change(int cell, SlotState before, SlotState after) {
        public Change {
            Objects.requireNonNull(before, "before");
            Objects.requireNonNull(after, "after");
            if (cell < 0 || before.equals(after)) {
                throw new IllegalArgumentException("a change needs a cell and a different value");
            }
        }
    }

    /** Produced only after the complete target and every changed cell have been checked. */
    public static final class Plan {
        private final List<SlotState> storageBefore;
        private final SlotState sourceBefore;
        private final SlotTarget target;
        private final List<Change> changes;
        private final FrozenCells protectedAfter;

        private Plan(Input input, SlotTarget target, List<Change> changes,
                FrozenCells protectedAfter) {
            this.storageBefore = input.cells();
            this.sourceBefore = input.incoming();
            this.target = target;
            this.changes = List.copyOf(changes);
            this.protectedAfter = protectedAfter;
        }

        public List<SlotState> storageBefore() {
            return storageBefore;
        }

        public SlotState sourceBefore() {
            return sourceBefore;
        }

        public SlotState sourceAfter() {
            return SlotState.EMPTY;
        }

        public SlotTarget target() {
            return target;
        }

        public List<Change> changes() {
            return changes;
        }

        public FrozenCells protectedAfter() {
            return protectedAfter;
        }
    }

    public static Result plan(Input input) {
        Objects.requireNonNull(input, "input");
        if (!input.incoming().isOccupied()) {
            return new Result.Empty();
        }
        int size = input.shape().cellCount();
        if (input.cells().size() != size || input.slots().size() != size
                || input.frozen().indices().stream().anyMatch(cell -> cell < 0 || cell >= size)) {
            return new Result.Refused(Reason.INVALID_INPUT);
        }
        if (input.slots().stream().anyMatch(slot -> !slot.known())) {
            return new Result.Refused(Reason.UNSUPPORTED_SLOT);
        }
        List<SlotState> counted = new ArrayList<>(input.cells());
        counted.add(input.incoming());
        if (!validCounts(counted, input.frozen(), input.stackLimits())) {
            return new Result.Refused(Reason.INVALID_INPUT);
        }
        LayoutPlanner.Result result = input.settings().plannerFor(input.shape())
                .withFrozen(input.frozen()).arrange(
                        ContainerContents.of(counted, input.frozen(), input.stackLimits()::get));
        if (result instanceof LayoutPlanner.Result.Unresolved unresolved) {
            return new Result.Unresolved(unresolved.items());
        }
        LayoutPlanner.Result.Layout layout = (LayoutPlanner.Result.Layout) result;
        if (layout.overflowed()) {
            return new Result.Capacity(layout.placement().regionsNeeded(),
                    layout.placement().layout().regionCount());
        }
        SlotTarget target = SlotTarget.from(layout.placement(), input.cells(), input.frozen());
        if (!cargo(counted).equals(cargo(target.cells()))) {
            return new Result.Refused(Reason.INCONSISTENT_TARGET);
        }
        List<Change> changes = new ArrayList<>();
        for (int cell = 0; cell < size; cell++) {
            SlotState before = input.cells().get(cell);
            SlotState after = target.at(cell);
            if (before.equals(after)) {
                continue;
            }
            if (input.frozen().contains(cell)) {
                return new Result.Refused(Reason.INCONSISTENT_TARGET);
            }
            SlotPolicy slot = input.slots().get(cell);
            if ((before.isOccupied() && !slot.mayPickup())
                    || (after.isOccupied() && after.count() > slot.maximum().applyAsInt(after.item()))) {
                return new Result.Refused(Reason.ILLEGAL_TARGET);
            }
            changes.add(new Change(cell, before, after));
        }
        List<Integer> protectedCells = new ArrayList<>(input.frozen().indices());
        if (input.protectArrival().test(input.incoming().item())) {
            for (int cell = 0; cell < size; cell++) {
                if (input.incoming().item().equals(target.at(cell).item())) {
                    protectedCells.add(cell);
                }
            }
        }
        return new Result.Ready(new Plan(input, target, changes, FrozenCells.at(protectedCells)));
    }

    private static boolean validCounts(List<SlotState> counted, FrozenCells frozen,
            Map<StackKey, Integer> limits) {
        Map<StackKey, Long> totals = new HashMap<>();
        for (int cell = 0; cell < counted.size(); cell++) {
            SlotState state = counted.get(cell);
            if (frozen.contains(cell) || !state.isOccupied()) {
                continue;
            }
            Integer maximum = limits.get(state.item());
            if (maximum == null || maximum < 1 || state.count() > maximum) {
                return false;
            }
            long total = totals.merge(state.item(), (long) state.count(), Long::sum);
            if (total > Integer.MAX_VALUE) {
                return false;
            }
        }
        return true;
    }

    private static Map<StackKey, Long> cargo(List<SlotState> cells) {
        Map<StackKey, Long> totals = new HashMap<>();
        for (SlotState state : cells) {
            if (state.isOccupied()) {
                totals.merge(state.item(), (long) state.count(), Long::sum);
            }
        }
        return totals;
    }
}
