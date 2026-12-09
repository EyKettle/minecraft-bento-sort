package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Early arrival and later edits have different lifetimes. */
class OpenSortGateTest {

    @Test
    void aContainerThatIsStillArrivingIsWaitedFor() {
        OpenSortGate<String> gate = new OpenSortGate<>();
        assertEquals(OpenSortGate.Step.WAIT, gate.advance("", 2));
        assertEquals(OpenSortGate.Step.WAIT, gate.advance("a", 2));
        assertEquals(OpenSortGate.Step.SORT, gate.advance("a", 2));
    }

    @Test
    void oneSettledReadIsEnoughWhenAskedFor() {
        OpenSortGate<String> gate = new OpenSortGate<>();
        assertEquals(OpenSortGate.Step.SORT, gate.advance("anything", 1));
    }

    @Test
    void aScreenIsSortedOnlyOnce() {
        OpenSortGate<String> gate = new OpenSortGate<>();
        gate.advance("a", 1);
        assertEquals(OpenSortGate.Step.SPENT, gate.advance("a", 1));
        assertEquals(OpenSortGate.Step.SPENT, gate.advance("b", 1));
        assertTrue(gate.isSpent());
    }

    @Test
    void contentsThatKeepChangingKeepTheGateWaiting() {
        OpenSortGate<String> gate = new OpenSortGate<>();
        for (int tick = 0; tick < 20; tick++) {
            assertEquals(OpenSortGate.Step.WAIT, gate.advance("look-" + tick, 2));
        }
        assertEquals(OpenSortGate.Step.SORT, gate.advance("look-19", 2));
    }

    @Test
    void aGateStartsUnsorted() {
        assertFalse(new OpenSortGate<String>().isSpent());
    }

    @Test
    void aQuietSpellBelowOneIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new OpenSortGate<String>().advance("a", 0));
        assertThrows(IllegalArgumentException.class,
                () -> new OpenSortGate<String>().advance("a", -1));
    }

    @Test
    void aNullFingerprintIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new OpenSortGate<String>().advance(null, 1));
    }
}
