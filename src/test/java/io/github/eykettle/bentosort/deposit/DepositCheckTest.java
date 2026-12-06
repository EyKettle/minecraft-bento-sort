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
 *
 * <p>The direction is the case worth stating: a deposit takes a stack **from the
 * player's own inventory** and puts it **into the container**. A shift-click on a player
 * slot pushes toward the container, so the source is a player slot; a request naming a
 * container slot as its source is asking to move something the other way, which is a
 * withdrawal and not this mod's business.
 */
class DepositCheckTest {

    private static final int CONTAINER_ID = 7;
    private static final int FIRST_PLAYER_SLOT = 27;
    private static final IntPredicate PLAYER_SLOTS = slot -> slot >= FIRST_PLAYER_SLOT;
    private static final IntPredicate CONTAINER_SLOTS = slot -> slot < FIRST_PLAYER_SLOT;
    private static final IntPredicate HOLDS_AN_ITEM = slot -> slot == 0 || slot == 30;

    private static String refuse(DepositRequest request) {
        return DepositCheck.refusal(request, CONTAINER_ID, PLAYER_SLOTS, CONTAINER_SLOTS,
                HOLDS_AN_ITEM).orElse(null);
    }

    @Test
    void aCoherentRequestIsAllowed() {
        assertEquals(null, refuse(new DepositRequest(CONTAINER_ID, 30, List.of(1, 2))));
    }

    @Test
    void aRequestForAnotherContainerIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID + 1, 30, List.of(1)))
                .contains("container changed"));
    }

    @Test
    void aTargetInThePlayerInventoryIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 30, List.of(28)))
                .contains("outside the container"),
                "slot 28 is in the player's own inventory, so the stack would not reach the"
                        + " container at all");
    }

    @Test
    void aStackFromTheContainerIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 0, List.of(1)))
                .contains("not in the player's inventory"),
                "a request whose source is a container slot is a withdrawal, not a deposit");
    }

    @Test
    void aRequestWithNoTargetIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 30, List.of())).contains("no target"));
    }

    @Test
    void aDoubledTargetIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 30, List.of(1, 1))).contains("twice"));
    }

    @Test
    void aStackThatIsNoLongerThereIsRefused() {
        assertTrue(refuse(new DepositRequest(CONTAINER_ID, 31, List.of(1))).contains("gone"),
                "slot 31 holds nothing, so there is nothing to deposit");
    }

    @Test
    void everyRefusalNamesTheReason() {
        List<DepositRequest> wrong = List.of(
                new DepositRequest(CONTAINER_ID + 1, 30, List.of(1)),
                new DepositRequest(CONTAINER_ID, 30, List.of()),
                new DepositRequest(CONTAINER_ID, 30, List.of(1, 1)),
                new DepositRequest(CONTAINER_ID, 0, List.of(1)),
                new DepositRequest(CONTAINER_ID, 31, List.of(1)),
                new DepositRequest(CONTAINER_ID, 30, List.of(99)));

        Set<String> reasons = wrong.stream().map(DepositCheckTest::refuse)
                .collect(java.util.stream.Collectors.toSet());

        assertTrue(reasons.stream().allMatch(reason -> reason != null && !reason.isBlank()),
                "every refusal should say why: " + reasons);
        assertEquals(wrong.size(), reasons.size(),
                "each kind of fault should be told apart from the others: " + reasons);
    }
}
