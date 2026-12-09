package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class OpenSortGatesTest {

    private static Optional<String> observe(OpenSortGates<String> gates, Object menu,
            String fingerprint, int settledAfter) {
        return gates.observe(menu,
                () -> Optional.of(new OpenSortGates.Observation<>(fingerprint, fingerprint)),
                settledAfter);
    }

    @Test
    void theSameMenuIsReadOnlyUntilItsOpeningIsConsumed() {
        OpenSortGates<String> gates = new OpenSortGates<>();
        Object menu = new Object();
        AtomicInteger reads = new AtomicInteger();
        Supplier<Optional<OpenSortGates.Observation<String, String>>> read = () -> {
            reads.incrementAndGet();
            return Optional.of(new OpenSortGates.Observation<>("contents", "area"));
        };
        assertTrue(gates.observe(menu, read, 2).isEmpty());
        assertEquals(Optional.of("area"), gates.observe(menu, read, 2));
        for (int tick = 0; tick < 20; tick++) {
            assertTrue(gates.observe(menu, read, 2).isEmpty());
        }
        assertEquals(2, reads.get());
    }

    @Test
    void anotherMenuGetsAnObservationEvenWhenItsProtocolIdWasReused() {
        record Menu(int protocolId) { }
        Menu first = new Menu(7);
        Menu next = new Menu(7);
        assertEquals(first, next);
        OpenSortGates<String> gates = new OpenSortGates<>();
        assertEquals(Optional.of("first"), observe(gates, first, "first", 1));
        assertEquals(Optional.of("next"), observe(gates, next, "next", 1));
        assertTrue(gates.isSpent());
    }

    @Test
    void workingInsideOneMenuDoesNotRearmIt() {
        OpenSortGates<String> gates = new OpenSortGates<>();
        Object menu = new Object();
        assertEquals(Optional.of("a"), observe(gates, menu, "a", 1));
        assertTrue(gates.observe(menu, () -> {
            throw new AssertionError("a spent opening must not read new slot or cursor contents");
        }, 1).isEmpty());
    }

    @Test
    void forgettingMakesTheNextLookANewOpen() {
        OpenSortGates<String> gates = new OpenSortGates<>();
        Object menu = new Object();
        observe(gates, menu, "a", 1);
        gates.forget();
        assertFalse(gates.isSpent());
        assertEquals(Optional.of("a"), observe(gates, menu, "a", 1));
    }

    @Test
    void aMenuWithoutEligibleWorkIsConsumedWithoutRepeatedReads() {
        OpenSortGates<String> gates = new OpenSortGates<>();
        Object menu = new Object();
        AtomicInteger reads = new AtomicInteger();
        for (int tick = 0; tick < 20; tick++) {
            assertTrue(gates.observe(menu, () -> {
                reads.incrementAndGet();
                return Optional.empty();
            }, 2).isEmpty());
        }
        assertEquals(1, reads.get());
        assertTrue(gates.isSpent());
    }

    @Test
    void oneMenuStillWaitsForItsContentsAndReturnsTheLatestObservedValue() {
        OpenSortGates<String> gates = new OpenSortGates<>();
        Object menu = new Object();
        assertTrue(observe(gates, menu, "", 2).isEmpty());
        assertTrue(observe(gates, menu, "arrived", 2).isEmpty());
        assertEquals(Optional.of("current-area"), gates.observe(menu,
                () -> Optional.of(new OpenSortGates.Observation<>("arrived", "current-area")), 2));
    }
}
