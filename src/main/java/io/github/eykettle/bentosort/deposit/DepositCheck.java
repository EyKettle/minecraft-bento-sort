package io.github.eykettle.bentosort.deposit;

import java.util.Optional;
import java.util.function.IntPredicate;

/**
 * The check a deposit request has to pass before anything moves.
 *
 * <p>This is the trust boundary. A client is free to be confused, out of date or
 * hostile, and the items belong to the player, so nothing the request says is taken on
 * faith: the container has to be the one open, the stack has to come from the player's
 * own half of the menu, each destination has to be one of the container's own slots, and
 * the request has to ask for something coherent.
 *
 * <p>The direction is the part worth stating: a deposit takes a stack *from* the player
 * and puts it *into* the container. A request naming a container slot as its source is
 * asking to move something the other way, which is a withdrawal and not this mod's
 * business.
 *
 * <p>The check is a pure function of the request and two facts about the menu — which
 * slots belong to the player and which hold an item — so it can be exercised without a
 * running game.
 */
public final class DepositCheck {

    private DepositCheck() {
    }

    /**
     * Why a request was refused, or empty when it may proceed.
     *
     * @param request          what the client asked for
     * @param openContainerId  the menu the player currently has open
     * @param isPlayerSlot     whether a menu slot belongs to the player's own inventory
     * @param isContainerSlot  whether a menu slot belongs to the open container
     * @param holdsAnItem      whether a menu slot currently holds a stack
     */
    public static Optional<String> refusal(DepositRequest request, int openContainerId,
            IntPredicate isPlayerSlot, IntPredicate isContainerSlot,
            IntPredicate holdsAnItem) {
        if (request.containerId() != openContainerId) {
            return Optional.of("the container changed");
        }
        if (!request.hasTargets()) {
            return Optional.of("the request names no target");
        }
        if (request.repeatsATarget()) {
            return Optional.of("the request names a target twice");
        }
        if (!isPlayerSlot.test(request.fromSlot())) {
            return Optional.of("the stack is not in the player's inventory");
        }
        if (!holdsAnItem.test(request.fromSlot())) {
            return Optional.of("the stack is gone");
        }
        if (request.targetsItsSource()) {
            return Optional.of("the request targets the stack's own slot");
        }
        for (int slot : request.toSlots()) {
            if (!isContainerSlot.test(slot)) {
                return Optional.of("a target is outside the container");
            }
        }
        return Optional.empty();
    }
}
