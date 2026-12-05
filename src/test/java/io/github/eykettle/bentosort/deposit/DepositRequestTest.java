package io.github.eykettle.bentosort.deposit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * What a shift-click becomes.
 *
 * <p>These tests pin the two-fact rule: managed deposit off means vanilla whatever
 * the other side has, and on means the server route only when the other side can take
 * it. They also pin the check the server runs before it moves anything, which is the
 * one place a hostile or out-of-date client could otherwise reach an item it does not
 * own.
 */
class DepositRequestTest {

    @Test
    void managedDepositOffLeavesTheClickAlone() {
        assertEquals(DepositRoute.VANILLA, DepositRoute.choose(false, false));
        assertEquals(DepositRoute.VANILLA, DepositRoute.choose(false, true));
    }

    @Test
    void managedDepositOnTakesTheServerRouteOnlyWhenTheOtherSideHasTheMod() {
        assertEquals(DepositRoute.SERVER, DepositRoute.choose(true, true));
        assertEquals(DepositRoute.CLIENT, DepositRoute.choose(true, false));
    }

    @Test
    void aRequestThatNamesTargetsSaysSo() {
        assertTrue(new DepositRequest(3, 0, List.of(1, 2, 5)).hasTargets());
        assertFalse(new DepositRequest(3, 0, List.of()).hasTargets());
    }

    @Test
    void aRequestThatNamesTheSameSlotTwiceIsDetected() {
        assertTrue(new DepositRequest(3, 0, List.of(1, 1)).repeatsATarget(),
                "a doubled target would be counted twice when deciding how much room there is");
        assertFalse(new DepositRequest(3, 0, List.of(1, 2)).repeatsATarget());
    }

    @Test
    void aRequestThatTargetsTheStacksOwnSlotIsDetected() {
        assertTrue(new DepositRequest(3, 4, List.of(4)).targetsItsSource());
        assertFalse(new DepositRequest(3, 4, List.of(5)).targetsItsSource());
    }
}
