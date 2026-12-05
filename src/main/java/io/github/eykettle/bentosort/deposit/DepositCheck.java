package io.github.eykettle.bentosort.deposit;

import java.util.Optional;
import java.util.function.IntPredicate;

/**
 * The check a deposit request has to pass before anything moves.
 *
 * <p>This is the trust boundary. A client is free to be confused, out of date or
 * hostile, and the items belong to the player, so nothing the request says is taken on
 * faith: the container has to be the one open, each named slot has to belong to that
 * container rather than to the player's own inventory, and the request has to ask for
 * something coherent.
 *
 * <p>The check is a pure function of the request and two facts about the menu — which
 * slots the container owns, and which slot currently holds the stack — so it can be
 * exercised without a running game.
 */
public final class DepositCheck {

    private DepositCheck() {
    }

    /** Why a request was refused, or empty when it may proceed. */
    public static Optional<String> refusal(DepositRequest request, int openContainerId,
            IntPredicate isContainerSlot, IntPredicate holdsAnItem) {
        if (request.containerId() != openContainerId) {
            return Optional.of("the container changed");
        }
        if (!request.hasTargets()) {
            return Optional.of("the request names no target");
        }
        if (request.repeatsATarget()) {
            return Optional.of("the request names a target twice");
        }
        if (!isContainerSlot.test(request.fromSlot())) {
            return Optional.of("the stack is not in the container");
        }
        if (request.targetsItsSource()) {
            return Optional.of("the request targets the stack's own slot");
        }
        if (!holdsAnItem.test(request.fromSlot())) {
            return Optional.of("the stack is gone");
        }
        for (int slot : request.toSlots()) {
            if (!isContainerSlot.test(slot)) {
                return Optional.of("a target is outside the container");
            }
        }
        return Optional.empty();
    }
}
