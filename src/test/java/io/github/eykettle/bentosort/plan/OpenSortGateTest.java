package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * When a container that was just opened may be sorted.
 *
 * <p>Two failures are being ruled out. Sorting too early sorts the empty menu the
 * client had before the contents arrived; sorting again after every change makes the
 * container move under the player's hand while they are using it.
 */
class OpenSortGateTest {

    @Test
    void aContainerThatIsStillArrivingIsWaitedFor() {
        OpenSortGate gate = new OpenSortGate();

        assertEquals(OpenSortGate.Step.WAIT, gate.advance("", 2),
                "the first look is a change and counts once");
        assertEquals(OpenSortGate.Step.WAIT, gate.advance("a", 2),
                "the contents arriving is another change, so the count starts over");
        assertEquals(OpenSortGate.Step.SORT, gate.advance("a", 2),
                "the same contents twice in a row means the container has settled");
    }

    @Test
    void oneSettledReadIsEnoughWhenAskedFor() {
        OpenSortGate gate = new OpenSortGate();

        assertEquals(OpenSortGate.Step.SORT, gate.advance("anything", 1));
    }

    @Test
    void aScreenIsSortedOnlyOnce() {
        OpenSortGate gate = new OpenSortGate();
        gate.advance("a", 1);

        assertEquals(OpenSortGate.Step.SPENT, gate.advance("a", 1));
        assertEquals(OpenSortGate.Step.SPENT, gate.advance("b", 1),
                "the player moving something afterwards does not ask for another sort");
        assertTrue(gate.hasFired());
    }

    @Test
    void contentsThatKeepChangingKeepTheGateWaiting() {
        OpenSortGate gate = new OpenSortGate();

        for (int tick = 0; tick < 20; tick++) {
            assertEquals(OpenSortGate.Step.WAIT, gate.advance("look-" + tick, 2),
                    "tick " + tick + " still differs from the one before it");
        }
        assertEquals(OpenSortGate.Step.SORT, gate.advance("look-19", 2),
                "the same read twice fires; the twenty before it never repeated");
    }

    @Test
    void aGateStartsUnsorted() {
        assertFalse(new OpenSortGate().hasFired());
    }

    @Test
    void aQuietSpellBelowOneIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new OpenSortGate().advance("a", 0));
        assertThrows(IllegalArgumentException.class,
                () -> new OpenSortGate().advance("a", -1));
    }

    @Test
    void aNullFingerprintIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new OpenSortGate().advance(null, 1));
    }
}
