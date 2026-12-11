package io.github.eykettle.bentosort.deposit;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/** One disposition of an eligible Shift deposit, not a transport or another layout rule. */
public final class DifferentialDepositPolicy {

    private DifferentialDepositPolicy() {
    }

    public record Options(boolean differentialSort, boolean alwaysDeposit) {}

    /** The current input's actions; the original transfer has no follow-up sort. */
    public interface Actions {
        void submit(WholeDepositPlanner.Plan plan);
        void capacity(WholeDepositPlanner.Result.Capacity result);
        void original();
        void refuse(WholeDepositPlanner.Result result);
    }

    /** Absence leaves the input to its existing route. */
    public static Optional<Attempt> begin(DepositMode mode, Options options,
            boolean eligibleShift, boolean capable) {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(options, "options");
        if (mode == DepositMode.OFF || !options.differentialSort() || !eligibleShift || !capable) {
            return Optional.empty();
        }
        return Optional.of(new Attempt(options.alwaysDeposit()));
    }

    public static final class Attempt {
        private final boolean alwaysDeposit;
        private final AtomicBoolean consumed = new AtomicBoolean();

        private Attempt(boolean alwaysDeposit) {
            this.alwaysDeposit = alwaysDeposit;
        }

        /** Resolves the local complete-stack preflight, before any custom request is sent. */
        public void complete(WholeDepositPlanner.Result result, Actions actions) {
            Objects.requireNonNull(result, "result");
            Objects.requireNonNull(actions, "actions");
            if (!consumed.compareAndSet(false, true)) {
                return;
            }
            if (result instanceof WholeDepositPlanner.Result.Ready ready) {
                actions.submit(ready.plan());
            } else if (result instanceof WholeDepositPlanner.Result.Capacity capacity) {
                if (alwaysDeposit) {
                    actions.original();
                } else {
                    actions.capacity(capacity);
                }
            } else {
                actions.refuse(result);
            }
        }

        /** Stale, duplicate or unknown transport outcomes do not become a new transfer. */
        public void cancel() {
            consumed.set(true);
        }
    }
}
