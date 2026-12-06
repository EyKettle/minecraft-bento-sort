package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.slots.SortableArea;
import io.github.eykettle.bentosort.slots.WorkstationMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * What this mod may touch on the open screen, and why not when it may touch nothing.
 *
 * <p>Every path that acts on a container asks here first: a key press, a sort that
 * follows a deposit, a sort on open, and the deposit itself. One gate rather than a
 * check per path, because the paths differ in what they do and not in what they are
 * allowed to do — a check repeated at each of them is a check that one of them will
 * eventually miss, and the one that missed is the one that rearranges a crafting grid
 * mid-recipe.
 *
 * <p>The menu's own type is the honest answer and is what this asks for first, but it
 * is not always there: the player's own inventory and the creative item picker build
 * their menus without a type, and asking throws. Those two are not containers anyone
 * puts things away in, so a menu that cannot name its type is left alone — which is the
 * right answer and also the safe one.
 */
final class MenuKinds {

    private MenuKinds() {
    }

    /** What the open screen allows. */
    sealed interface Reach {

        /** A rectangle of slots this mod may sort and deposit into. */
        record Area(SortableArea area) implements Reach {
        }

        /** The menu names no type, so it is the player's own inventory or the creative picker. */
        record NotStorage() implements Reach {
        }

        /** The menu is a workstation: it holds a task, not storage. */
        record Workstation() implements Reach {
        }

        /** The menu is storage, but its slots do not form a rectangle this mod can lay out. */
        record NoGrid() implements Reach {
        }
    }

    /**
     * Resolves what the screen allows.
     *
     * @param screen           the open screen
     * @param hoveredMenuIndex the menu slot under the pointer, or a negative number for none
     */
    static Reach reach(AbstractContainerScreen<?> screen, int hoveredMenuIndex) {
        AbstractContainerMenu menu = screen.getMenu();
        String path = pathOf(menu);
        if (path.isEmpty()) {
            return new Reach.NotStorage();
        }
        if (WorkstationMenus.isWorkstation(path)) {
            return new Reach.Workstation();
        }
        MenuReader.MenuView view = MenuReader.describe(menu, Minecraft.getInstance().player);
        return SortableArea.of(view.slots(), hoveredMenuIndex, view.playerContainer())
                .<Reach>map(Reach.Area::new)
                .orElseGet(Reach.NoGrid::new);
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
}
