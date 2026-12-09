package io.github.eykettle.bentosort.slots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Which screen is which, and the fact that every menu the game ships is accounted for. */
class MenuTypesTest {

    /** Every menu the game registers, as it registers them. */
    private static final Set<String> SHIPPED = Set.of(
            "generic_9x1", "generic_9x2", "generic_9x3", "generic_9x4", "generic_9x5",
            "generic_9x6", "generic_3x3", "crafter_3x3", "anvil", "beacon", "blast_furnace",
            "brewing_stand", "cartography_table", "crafting", "enchantment", "furnace",
            "grindstone", "hopper", "lectern", "loom", "merchant", "shulker_box", "smithing",
            "smoker", "stonecutter");

    @Test
    void everyMenuTheGameShipsIsClassified() {
        Set<String> missing = new HashSet<>(SHIPPED);
        missing.removeAll(MenuTypes.known());
        assertTrue(missing.isEmpty(), "unclassified menus: " + missing);
    }

    @Test
    void theTableNamesNoMenuTheGameDoesNotShip() {
        Set<String> extra = new HashSet<>(MenuTypes.known());
        extra.removeAll(SHIPPED);
        assertTrue(extra.isEmpty(), "classified but not shipped: " + extra);
    }

    @Test
    void everyClassifiedNameIsOnExactlyOneList() {
        for (String name : MenuTypes.known()) {
            long lists = List.of(MenuKind.STORAGE, MenuKind.CRAFTING).stream()
                    .filter(kind -> MenuTypes.namesOf(kind).contains(name))
                    .count();
            assertEquals(1, lists, name + " is on " + lists + " lists");
        }
    }

    @Test
    void aChestIsStorage() {
        assertEquals(MenuKind.STORAGE, MenuTypes.kindOf("minecraft:generic_9x6"));
        assertEquals(MenuKind.STORAGE, MenuTypes.kindOf("minecraft:shulker_box"));
        assertEquals(MenuKind.STORAGE, MenuTypes.kindOf("minecraft:hopper"));
    }

    @Test
    void aCraftingTableIsNotStorageEvenThoughItsGridIsARectangle() {
        assertEquals(MenuKind.CRAFTING, MenuTypes.kindOf("minecraft:crafting"));
        assertEquals(MenuKind.CRAFTING, MenuTypes.kindOf("minecraft:furnace"));
        assertEquals(MenuKind.CRAFTING, MenuTypes.kindOf("minecraft:anvil"));
    }

    @Test
    void anAbsentTypeDoesNotIdentifyThePlayersOwnMenu() {
        assertEquals(MenuKind.UNKNOWN, MenuTypes.kindOf(""));
        assertEquals(MenuKind.UNKNOWN, MenuTypes.kindOf("generic_9x3"));
    }

    @Test
    void anotherNamespaceCannotBorrowAnyVanillaPath() {
        for (String path : MenuTypes.known()) {
            assertEquals(MenuKind.UNKNOWN, MenuTypes.kindOf("example:" + path));
        }
    }

    @Test
    void aMenuFromAnotherModIsUnknownRatherThanGuessedAt() {
        assertEquals(MenuKind.UNKNOWN, MenuTypes.kindOf("some_mod_crate"));
        assertEquals(MenuKind.UNKNOWN, MenuTypes.kindOf("sophisticatedstorage_barrel"));
    }
}
