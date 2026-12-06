package io.github.eykettle.bentosort.deposit;

/**
 * What happens to a stack a player moves from one container into another.
 *
 * <p>A shift-click sends `QUICK_MOVE` and the side that handles the click picks the
 * cell, so a client on its own cannot choose where the stack lands. This enum answers
 * what to do about that, from the player's mode and one fact about the connection.
 *
 * <p>Three of the six answers move a stack, one of them in a single step and one over
 * two passes; the rest leave the click to the game.
 */
public enum DepositRoute {

    /** The click runs as vanilla and nothing follows it. */
    VANILLA,

    /**
     * Send a request naming the cells, and the server places the stack in one step.
     *
     * <p>Available only when the other side has the mod. It is the only route with no
     * moment where the stack sits in a cell it does not belong in.
     */
    SERVER,

    /**
     * Let the vanilla click happen, then sort the region the stack belongs to.
     *
     * <p>The stack is visible in the wrong cell until the sort reaches it. This route
     * exists only because the player chose {@link DepositMode#ALWAYS}.
     */
    CLIENT;

    /**
     * The route a transfer takes.
     *
     * @param mode            the player's setting
     * @param otherSideHasMod whether the other side answered that it has this mod
     */
    public static DepositRoute choose(DepositMode mode, boolean otherSideHasMod) {
        if (mode == DepositMode.OFF) {
            return VANILLA;
        }
        if (otherSideHasMod) {
            return SERVER;
        }
        return mode == DepositMode.ALWAYS ? CLIENT : VANILLA;
    }
}
