package io.github.eykettle.bentosort.slots;

/**
 * What an open screen is, as far as this mod is concerned.
 *
 * <p>Only {@link #STORAGE} and {@link #OWN_INVENTORY} may be rearranged, and they
 * differ in which container of the screen is meant. The other two are refused, but
 * they are refused for different reasons and a player is owed the difference:
 * {@link #CRAFTING} is a screen that holds a task, and {@link #UNKNOWN} is a screen
 * this mod has never met.
 */
public enum MenuKind {

    /** A chest, barrel, shulker box, hopper: storage the player puts things away in. */
    STORAGE,

    /** A screen built around a grid or inputs whose order means something. */
    CRAFTING,

    /** The player's own inventory screen, and the creative item picker beside it. */
    OWN_INVENTORY,

    /** A menu from another mod, or one whose type this mod has no answer for. */
    UNKNOWN
}
