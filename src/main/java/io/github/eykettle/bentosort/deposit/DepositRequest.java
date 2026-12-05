package io.github.eykettle.bentosort.deposit;

import java.util.List;

/**
 * Where one deposit should go, as the client asks for it and the server checks it.
 *
 * <p>The cells are given in the order to try them, and are positions inside the
 * container's own slot range, not menu slot ids: the menu's slot numbering depends on
 * how many slots the player's inventory contributes, which the server and the client
 * agree on only because they built the same menu. A container-relative cell is the
 * same number on both sides for the reason the layout is computed in it.
 *
 * @param containerId the menu the player has open, which the server re-checks
 * @param fromCell    where the stack is now, inside the same container
 * @param toCells     the cells to try, in order
 */
public record DepositRequest(int containerId, int fromCell, List<Integer> toCells) {

    public DepositRequest {
        if (fromCell < 0) {
            throw new IllegalArgumentException("fromCell must not be negative, was " + fromCell);
        }
        toCells = List.copyOf(toCells);
        for (int cell : toCells) {
            if (cell < 0) {
                throw new IllegalArgumentException("a target cell must not be negative, was " + cell);
            }
        }
    }

    /** The same request, kept only when every cell lies inside a container of this size. */
    public boolean fitsInside(int containerSize) {
        if (containerSize < 1 || fromCell >= containerSize) {
            return false;
        }
        for (int cell : toCells) {
            if (cell >= containerSize) {
                return false;
            }
        }
        return !toCells.isEmpty();
    }
}
