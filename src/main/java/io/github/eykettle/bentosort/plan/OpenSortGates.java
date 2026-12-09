package io.github.eykettle.bentosort.plan;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/** Observes one opening until its work is consumed, without reading a spent menu. */
public final class OpenSortGates {

    public record Observation<T>(String fingerprint, T value) {
        public Observation {
            Objects.requireNonNull(fingerprint, "fingerprint");
            Objects.requireNonNull(value, "value");
        }
    }

    private OpenSortGate gate;
    private Object menu;

    /** A new menu object is a new opening even if its protocol ID was reused. */
    public <T> Optional<T> observe(Object menuIdentity,
            Supplier<Optional<Observation<T>>> read, int settledAfter) {
        Objects.requireNonNull(menuIdentity, "menuIdentity");
        if (gate == null || menu != menuIdentity) {
            gate = new OpenSortGate();
            menu = menuIdentity;
        }
        if (gate.isSpent()) {
            return Optional.empty();
        }
        Optional<Observation<T>> observed = read.get();
        if (observed.isEmpty()) {
            gate.spend();
            return Optional.empty();
        }
        Observation<T> snapshot = observed.get();
        return gate.advance(snapshot.fingerprint(), settledAfter) == OpenSortGate.Step.SORT
                ? Optional.of(snapshot.value()) : Optional.empty();
    }

    public void forget() {
        gate = null;
        menu = null;
    }

    public boolean isSpent() {
        return gate != null && gate.isSpent();
    }
}
