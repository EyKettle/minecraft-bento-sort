package io.github.eykettle.bentosort.deposit;

import java.util.List;

/**
 * A client asking the server to put a stack where the layout says it belongs.
 *
 * <p>Slots are named by their menu slot id, which is the number both sides already
 * agree on because they built the same menu. The server does not take the client's
 * word for which of those belong to which half: it re-derives that from the menu
 * itself, so a destination in the player's inventory is refused rather than obeyed.
 *
 * @param containerId the menu the client believes is open, re-checked on receipt
 * @param fromSlot    the menu slot in the player's inventory holding the stack
 * @param toSlots     the menu slots in the container to fill, in order
 */
public record DepositRequest(int containerId, int fromSlot, List<Integer> toSlots) {

    public DepositRequest {
        if (fromSlot < 0) {
            throw new IllegalArgumentException("fromSlot must not be negative, was " + fromSlot);
        }
        toSlots = List.copyOf(toSlots);
        for (int slot : toSlots) {
            if (slot < 0) {
                throw new IllegalArgumentException("a target slot must not be negative, was " + slot);
            }
        }
    }

    /** Whether this request names any cell at all; one that names none moves nothing. */
    public boolean hasTargets() {
        return !toSlots.isEmpty();
    }

    /** Whether this request names the same slot twice, which would double-count room. */
    public boolean repeatsATarget() {
        return toSlots.stream().distinct().count() != toSlots.size();
    }

    /** Whether the stack's own slot is among the targets, which asks for nothing. */
    public boolean targetsItsSource() {
        return toSlots.contains(fromSlot);
    }
}
