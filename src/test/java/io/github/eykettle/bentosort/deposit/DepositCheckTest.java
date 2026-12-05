package io.github.eykettle.bentosort.deposit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;

/**
 * The check a client's request has to pass.
 *
 * <p>These tests pin the rule that the server decides what the request is allowed to
 * mean, not the client. Each case is one way a request can be wrong while still being
 * well-formed, which is exactly the shape a confused or hostile client produces.
 */
class DepositCheckTest {

    private static final int CONTAINER_ID = 7;
    private static final IntPredicate CONTAINER_SLOTS = slot -> slot < 27;
    private static final IntPredicate HOLDS_AN_ITEM = slot -> slot == 0 || slot == 5;

    private static String refuse(DepositRequest request) {
        return DepositCheck.refusal(request, CONTAINER_ID, CONTAINER_SLOTS, HOLDS_AN_ITEM)
                .orElse(null);
    }

    @Test
    void aCoherentRequestIsAllowed() {
        assertEquals(null, refuse(new DepositRequest(CONTAINER_ID, 0, List.of(1, 2))));
    }

    @Test
    void aRequestForAnotherContainerIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID + 1, 0, List.of(1)))
                .contains("container changed"));
    }

    @Test
    void aTargetInThePlayerInventoryIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 0, List.of(27)))
                .contains("outside the container"),
                "slot 27 is the first slot of the player's own inventory");
    }

    @Test
    void aStackFromThePlayerInventoryIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 30, List.of(1)))
                .contains("not in the container"),
                "moving a stack out of the container is a withdrawal, not a deposit");
    }

    @Test
    void aRequestWithNoTargetIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 0, List.of())).contains("no target"));
    }

    @Test
    void aDoubledTargetIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 0, List.of(1, 1))).contains("twice"));
    }

    @Test
    void aRequestThatTargetsItsOwnSlotIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 5, List.of(5))).contains("own slot"));
    }

    @Test
    void aStackThatIsNoLongerThereIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 3, List.of(1))).contains("gone"),
                "slot 3 does not hold anything, so there is nothing to deposit");
    }

    @Test
    void everyRefusalNamesTheReason() {
        List<DepositRequest> wrong = List.of(
                new DepositRequest(CONTAINER_ID + 1, 0, List.of(1)),
                new DepositRequest(CONTAINER_ID, 0, List.of()),
                new DepositRequest(CONTAINER_ID, 0, List.of(1, 1)),
                new DepositRequest(CONTAINER_ID, 30, List.of(1)),
                new DepositRequest(CONTAINER_ID, 5, List.of(5)),
                new DepositRequest(CONTAINER_ID, 3, List.of(1)),
                new DepositRequest(CONTAINER_ID, 0, List.of(99)));

        Set<String> reasons = wrong.stream().map(DepositCheckTest::refuse)
                .collect(java.util.stream.Collectors.toSet());

        assertTrue(reasons.stream().allMatch(reason -> reason != null && !reason.isBlank()),
                "every refusal should say why: " + reasons);
        assertEquals(wrong.size(), reasons.size(),
                "each kind of fault should be told apart from the others: " + reasons);
    }
}
