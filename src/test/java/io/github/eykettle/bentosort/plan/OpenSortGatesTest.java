package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Which container a gate belongs to.
 *
 * <p>The failure being ruled out is a gate that is replaced by something other than the
 * menu changing. A player with a chest open who picks a stack up and puts it back is
 * looking at the same chest; if that replaced the gate, the chest would be sorted again
 * after every click they make — under their hand, on an action they did not ask to have
 * rearranged.
 */
class OpenSortGatesTest {

    @Test
    void theSameMenuKeepsItsGate() {
        OpenSortGates gates = new OpenSortGates();
        gates.advance(7, "a", 1);

        assertEquals(OpenSortGate.Step.SPENT, gates.advance(7, "a", 1),
                "the same menu that was sorted must not be sorted again");
    }

    @Test
    void anotherMenuGetsItsOwnGate() {
        OpenSortGates gates = new OpenSortGates();
        gates.advance(7, "a", 1);

        assertEquals(OpenSortGate.Step.SORT, gates.advance(8, "a", 1),
                "a second container has not been sorted, whatever the first one did");
        assertTrue(gates.hasFired());
    }

    @Test
    void workingInsideOneMenuDoesNotRearmIt() {
        OpenSortGates gates = new OpenSortGates();
        assertEquals(OpenSortGate.Step.SORT, gates.advance(7, "a", 1));
        // The player takes a stack out, holds it, and puts it back. The fingerprint moves
        // with every one of those, and none of them is a reason to sort again.
        assertEquals(OpenSortGate.Step.SPENT, gates.advance(7, "b", 1));
        assertEquals(OpenSortGate.Step.SPENT, gates.advance(7, "", 1));
        assertEquals(OpenSortGate.Step.SPENT, gates.advance(7, "b", 1));
    }

    @Test
    void forgettingMakesTheNextLookANewOpen() {
        OpenSortGates gates = new OpenSortGates();
        gates.advance(7, "a", 1);
        gates.forget();

        assertFalse(gates.hasFired());
        assertEquals(OpenSortGate.Step.SORT, gates.advance(7, "a", 1),
                "a menu opened again is a new open, even when it is the same id");
    }

    @Test
    void oneMenuStillWaitsForItsContents() {
        OpenSortGates gates = new OpenSortGates();

        assertEquals(OpenSortGate.Step.WAIT, gates.advance(7, "", 2));
        assertEquals(OpenSortGate.Step.SORT, gates.advance(7, "", 2));
    }
}
