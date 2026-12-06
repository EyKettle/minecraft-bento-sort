package io.github.eykettle.bentosort.slots;

import java.util.List;

/**
 * One read of an open menu: what kind of screen it is, and what its slots are.
 *
 * <p>Both answers come from the same read and are carried together, because they are
 * leaves of one question. A caller that asked for the kind here and the slots there
 * would be reading the menu twice, and two reads of a menu that the game is still
 * filling are two different menus.
 *
 * @param kind            what kind of screen this is
 * @param slots           every menu slot, described
 * @param playerContainer the number the player's own inventory got among them, or a
 *                        negative number when the menu has none
 */
public record OpenedMenu(MenuKind kind, List<OwnedSlot> slots, int playerContainer) {

    public OpenedMenu {
        if (kind == null) {
            throw new IllegalArgumentException("kind may not be null");
        }
        slots = List.copyOf(slots);
    }
}
