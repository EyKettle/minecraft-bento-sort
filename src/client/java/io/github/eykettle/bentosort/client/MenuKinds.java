package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.slots.WorkstationMenus;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Reads which kind of menu is open, in the one form that is the same on both sides.
 *
 * <p>The menu's own type is the honest answer and is what this asks for first, but it
 * is not always there: the player's own inventory and the creative item picker build
 * their menus without a type, and asking throws. Those two are not containers anyone
 * puts things away in, so a menu that cannot name its type is left alone — which is
 * the right answer and also the safe one.
 */
final class MenuKinds {

    private MenuKinds() {
    }

    /**
     * The registry path of the menu's type, or an empty string when it has none.
     *
     * @param menu the menu to name
     */
    static String pathOf(AbstractContainerMenu menu) {
        try {
            Identifier id = BuiltInRegistries.MENU.getKey(menu.getType());
            return id == null ? "" : id.getPath();
        } catch (UnsupportedOperationException e) {
            return "";
        }
    }

    /**
     * Whether a sort may act on this menu at all.
     *
     * <p>A menu that cannot name its type is the player's own inventory or the
     * creative picker, neither of which this sorts. A named menu that is a workstation
     * holds a task rather than storage.
     */
    static boolean sortable(AbstractContainerMenu menu) {
        String path = pathOf(menu);
        return !path.isEmpty() && !WorkstationMenus.isWorkstation(path);
    }

    /**
     * Whether this screen is one a sort-on-open may rearrange.
     *
     * <p>Sorting on open is about containers, so the player's own inventory screen is
     * out even though a hand-pressed sort there would be allowed: a player who opens
     * their inventory to look at it has not asked for it to be rearranged, and the
     * whole point of pressing a key is that the moment is the player's.
     */
    static boolean sortsOnOpen(AbstractContainerScreen<?> screen) {
        return sortable(screen.getMenu());
    }
}
