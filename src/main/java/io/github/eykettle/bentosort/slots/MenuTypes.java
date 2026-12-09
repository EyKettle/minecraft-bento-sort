package io.github.eykettle.bentosort.slots;

import java.util.HashSet;
import java.util.Set;

/**
 * What the game's own menus are, by the name each one is registered under.
 *
 * <p>{@code MenuType} holds twenty-five menus and this table names every one of them.
 * The names are the registry's own membership rather than a copy of a choice made
 * somewhere else, so a menu cannot join the table by accident: it takes a line here,
 * and a line here is a decision someone made on purpose.
 *
 * <p>A menu that is not in the table belongs to another mod. It is {@link
 * MenuKind#UNKNOWN} rather than guessed at — this mod knows what a chest is, and does
 * not know what a mod's machine is however its slots happen to be laid out.
 */
public final class MenuTypes {

    private MenuTypes() {
    }

    private static final String VANILLA_PREFIX = "minecraft:";

    /** Menus a player puts things away in. */
    private static final Set<String> STORAGE = Set.of(
            "generic_9x1", "generic_9x2", "generic_9x3", "generic_9x4", "generic_9x5",
            "generic_9x6", "generic_3x3", "shulker_box", "hopper");

    /** Menus built around a grid or a set of inputs whose order carries meaning. */
    private static final Set<String> CRAFTING = Set.of(
            "crafting", "crafter_3x3", "anvil", "smithing", "grindstone", "loom",
            "cartography_table", "stonecutter", "enchantment", "merchant", "beacon",
            "brewing_stand", "furnace", "blast_furnace", "smoker", "lectern");

    /**
     * Every name above, so the table can be checked against the registry's membership
     * without opening a game.
     */
    private static final Set<String> KNOWN = union();

    /** What the menu's complete registered ID identifies; absence is unknown. */
    public static MenuKind kindOf(String registeredId) {
        if (!registeredId.startsWith(VANILLA_PREFIX)) {
            return MenuKind.UNKNOWN;
        }
        String path = registeredId.substring(VANILLA_PREFIX.length());
        if (STORAGE.contains(path)) {
            return MenuKind.STORAGE;
        }
        if (CRAFTING.contains(path)) {
            return MenuKind.CRAFTING;
        }
        return MenuKind.UNKNOWN;
    }

    /** Every menu name this table answers for. */
    public static Set<String> known() {
        return KNOWN;
    }

    /** The names of the menus of one kind, which the tests read back. */
    public static Set<String> namesOf(MenuKind kind) {
        return switch (kind) {
            case STORAGE -> STORAGE;
            case CRAFTING -> CRAFTING;
            case OWN_INVENTORY -> Set.of();
            case UNKNOWN -> Set.of();
        };
    }

    private static Set<String> union() {
        Set<String> all = new HashSet<>(STORAGE);
        all.addAll(CRAFTING);
        return Set.copyOf(all);
    }
}
