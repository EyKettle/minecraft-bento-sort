package io.github.eykettle.bentosort.plan;

/**
 * The gate for whichever container the player has open.
 *
 * <p>One gate per menu. A gate remembers that it already sorted its container, and a
 * player who opens one chest and then another has to be able to have the second sorted;
 * so the gate is keyed by the menu's identity rather than kept in one field that any
 * screen could reuse.
 *
 * <p>What the key may not be is anything that changes while a player works. A player
 * picking a stack up and putting it back down is looking at the same container the whole
 * time, and a gate that was replaced on the cursor moving would sort that container again
 * after every click — a rearrange they did not ask for, on every action they did.
 */
public final class OpenSortGates {

    private OpenSortGate gate;

    /** The menu the current gate belongs to, or -1 when there is none. */
    private int menu = -1;

    /**
     * Offers one observation of a menu and asks what to do.
     *
     * @param menuId       which menu is open
     * @param fingerprint  what the container holds now, as text
     * @param settledAfter how many identical reads in a row count as arrived
     */
    public OpenSortGate.Step advance(int menuId, String fingerprint, int settledAfter) {
        if (gate == null || menu != menuId) {
            gate = new OpenSortGate();
            menu = menuId;
        }
        return gate.advance(fingerprint, settledAfter);
    }

    /** Forgets the open menu, so the next one is treated as newly opened. */
    public void forget() {
        gate = null;
        menu = -1;
    }

    /** Whether the open menu has already been sorted. */
    public boolean hasFired() {
        return gate != null && gate.hasFired();
    }
}
