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
    void aRequestInsideTheContainerIsAccepted() {
        assertTrue(new DepositRequest(3, 0, List.of(1, 2, 5)).fitsInside(27));
    }

    @Test
    void aCellPastTheContainersEndIsRefused() {
        assertFalse(new DepositRequest(3, 0, List.of(27)).fitsInside(27),
                "cell 27 is the first cell of the player's inventory, not the container");
        assertFalse(new DepositRequest(3, 0, List.of(0, 99)).fitsInside(27),
                "one bad cell is enough to refuse the whole request");
    }

    @Test
    void aStackFromOutsideTheContainerIsRefused() {
        assertFalse(new DepositRequest(3, 30, List.of(0)).fitsInside(27),
                "a withdrawal is not a deposit, and the server should not move it");
    }

    @Test
    void aRequestWithNoTargetIsRefused() {
        assertFalse(new DepositRequest(3, 0, List.of()).fitsInside(27));
    }

    @Test
    void aContainerWithNoSlotsAcceptsNothing() {
        assertFalse(new DepositRequest(3, 0, List.of(0)).fitsInside(0));
    }
}
