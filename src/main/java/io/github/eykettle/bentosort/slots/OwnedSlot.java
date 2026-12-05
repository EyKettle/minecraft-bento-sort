package io.github.eykettle.bentosort.slots;

/**
 * One menu slot, reduced to what choosing a sortable area needs to know about it.
 *
 * <p>Everything here is read once from the game and never asked back: which menu
 * slot it is, where it is drawn, which container it belongs to, whether it accepts
 * an arbitrary item, and whether it sits in the hotbar.
 *
 * <p>The container is an {@code int} rather than the game's container object so
 * that choosing an area can be tested without a running game. Slots of one
 * container share a value; slots of different containers do not.
 */
public record OwnedSlot(
        int menuIndex,
        int x,
        int y,
        int containerId,
        boolean takesAnyItem,
        boolean hotbar) {

    public OwnedSlot {
        if (menuIndex < 0) {
            throw new IllegalArgumentException("menuIndex must not be negative, was " + menuIndex);
        }
    }
}
