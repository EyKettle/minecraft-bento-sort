package io.github.eykettle.bentosort.slots;

/**
 * One menu slot, reduced to what choosing a sortable area needs to know about it.
 *
 * <p>Everything here is read once from the game and never asked back: which menu
 * slot it is, where it is drawn, which container it belongs to, and which cell of
 * that container it fills. A cell of a player's inventory is numbered as the game
 * numbers it, so the main grid and the hotbar are told apart by cell number rather
 * than by a flag per slot.
 *
 * <p>The container is an {@code int} rather than the game's container object so
 * that choosing an area can be tested without a running game. Slots of one
 * container share a value; slots of different containers do not.
 *
 * @param menuIndex  the menu slot id the server knows this slot by
 * @param x          where the slot is drawn
 * @param y          where the slot is drawn
 * @param containerId which container of the menu this slot belongs to
 * @param cell       the cell this slot fills inside its container
 * @param takesAnyItem whether the slot accepts an arbitrary item
 */
public record OwnedSlot(
        int menuIndex,
        int x,
        int y,
        int containerId,
        int cell,
        boolean takesAnyItem) {

    public OwnedSlot {
        if (menuIndex < 0) {
            throw new IllegalArgumentException("menuIndex must not be negative, was " + menuIndex);
        }
        if (cell < 0) {
            throw new IllegalArgumentException("cell must not be negative, was " + cell);
        }
    }
}
