package io.github.eykettle.bentosort.deposit;

/**
 * Which half a shift-click asks for its destination from.
 *
 * <p>A shift-click sends `QUICK_MOVE` and the server picks the cell, so a client
 * cannot choose where a deposit lands by itself. There are two ways round it, and
 * which one is available depends on a fact this enum does not read: whether the
 * other side has this mod.
 */
public enum DepositRoute {

    /** Nothing about the click changes. */
    VANILLA,

    /**
     * Send a request naming the cells, and the server places the stack in one step.
     *
     * <p>Available only when the other side has the mod. It is the only route with
     * no moment where the stack sits in a cell it does not belong in.
     */
    SERVER,

    /**
     * Let the vanilla click happen, then sort the region the stack belongs to.
     *
     * <p>Available everywhere. The stack is visible in the wrong cell until the sort
     * reaches it, which is the price of working on a server without the mod.
     */
    CLIENT;

    /**
     * The route a shift-click takes.
     *
     * @param managedDeposit whether the player turned managed deposit on
     * @param otherSideHasMod whether the other side answered that it has this mod
     */
    public static DepositRoute choose(boolean managedDeposit, boolean otherSideHasMod) {
        if (!managedDeposit) {
            return VANILLA;
        }
        return otherSideHasMod ? SERVER : CLIENT;
    }
}
