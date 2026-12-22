package io.github.eykettle.bentosort.slots;

/**
 * How an open menu is classified for target selection.
 *
 * <p>{@link #STORAGE} identifies external storage, and {@link #OWN_INVENTORY} identifies the
 * player's inventory. {@link #CRAFTING} remains excluded from open-sort and deposits, but manual
 * sorting can target the player's inventory. {@link #UNKNOWN} covers menus without a known type.
 */
public enum MenuKind {

    /** A chest, barrel, shulker box, hopper: storage the player puts things away in. */
    STORAGE,

    /** A screen built around a grid or inputs whose order means something. */
    CRAFTING,

    /** The player's own inventory screen, including the inventory tab of the creative screen. */
    OWN_INVENTORY,

    /** A menu from another mod, or one whose type this mod has no answer for. */
    UNKNOWN
}
