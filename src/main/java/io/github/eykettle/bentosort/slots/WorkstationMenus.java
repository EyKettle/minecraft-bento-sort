package io.github.eykettle.bentosort.slots;

import java.util.Set;

/**
 * Which menus are workstations rather than places things are put away.
 *
 * <p>The list is an exclusion list, not a list of what may be sorted. A container is
 * anything whose slots form a rectangle; what has to be named is the menus where a
 * rectangle means something else and rearranging it would break the thing the player
 * opened. A crafting table is the case that matters: its nine slots are a grid, a
 * grid is exactly what this mod sorts, and sorting it would scramble a recipe being
 * assembled.
 *
 * <p>Written as names rather than classes because the class says less: one
 * {@code ChestMenu} serves a chest, a trapped chest, an ender chest and a barrel, and
 * an allowlist of classes would have to guess which block the player is standing at.
 * Names also let a modded container through — it is not on this list, so it is
 * treated as storage as soon as its slots form a shape.
 */
public final class WorkstationMenus {

    /**
     * The menus whose rectangle of slots is not storage.
     *
     * <p>Furnaces, brewing stands and anvils would be refused by shape alone, since
     * their slots do not line up; they are named anyway so that the reason a sort
     * does nothing there is a decision rather than an accident of pixel positions.
     * {@code crafting} and {@code crafter_3x3} are the two that would otherwise be
     * sorted.
     */
    private static final Set<String> WORKSTATIONS = Set.of(
            "crafting",
            "crafter_3x3",
            "anvil",
            "beacon",
            "blast_furnace",
            "brewing_stand",
            "cartography_table",
            "enchantment",
            "furnace",
            "grindstone",
            "lectern",
            "loom",
            "merchant",
            "smithing",
            "smoker",
            "stonecutter");

    private WorkstationMenus() {
    }

    /**
     * Whether a menu named {@code name} holds a task rather than storage.
     *
     * @param name the menu type's registry path, without its namespace
     */
    public static boolean isWorkstation(String name) {
        return WORKSTATIONS.contains(name);
    }
}
