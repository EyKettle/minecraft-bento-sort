package io.github.eykettle.bentosort.deposit;

/**
 * What the player asked this mod to do with a stack moved between containers.
 *
 * <p>The three are not degrees of one setting. `ALWAYS` and `PERFORMANCE` both take the
 * transfer over when they can, and differ in what they do when they cannot: one falls
 * back to the vanilla move and sorts afterwards, the other does nothing. `OFF` never
 * takes it over.
 *
 * <p>A player picks between them because the cost of the fallback is visible: the stack
 * appears in the cell vanilla chose and is then moved. That costs one round of clicks
 * and a moment of wrong position, which is a trade only the player can weigh.
 */
public enum DepositMode {

    /**
     * Take the transfer over when the other side can place it; otherwise let the vanilla
     * move happen and sort afterwards.
     *
     * <p>The stack is visible in the wrong cell until the sort reaches it. That is the
     * whole cost of this mode, and it is the reason the mode exists as a choice.
     */
    ALWAYS,

    /**
     * Take the transfer over when the other side can place it; otherwise leave the
     * transfer alone.
     *
     * <p>No intermediate position ever appears. A server without this mod gets a plain
     * vanilla move, which is what it would have done anyway.
     */
    PERFORMANCE,

    /** Never touch a transfer between containers. */
    OFF;

    /** A name a player can type, in the spelling the settings screen shows. */
    public String label() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
