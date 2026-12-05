package io.github.eykettle.bentosort.slots;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * What a press is allowed to reach, decided from the menu's name rather than from the
 * shape its slots happen to form.
 *
 * <p>The shapes agree far too often to be the rule. A crafting table's nine slots are
 * a three-by-three rectangle and so are a dispenser's; one is a recipe being
 * assembled and the other is storage. Only the menu's name tells them apart, so the
 * name is what the decision reads.
 */
class WorkstationMenusTest {

    @Test
    void aCraftingTableIsAWorkstation() {
        assertTrue(WorkstationMenus.isWorkstation("crafting"));
        assertTrue(WorkstationMenus.isWorkstation("crafter_3x3"),
                "the crafter's nine slots are a grid and would otherwise be sorted");
    }

    @Test
    void aFurnaceIsAWorkstation() {
        assertTrue(WorkstationMenus.isWorkstation("furnace"));
        assertTrue(WorkstationMenus.isWorkstation("blast_furnace"));
        assertTrue(WorkstationMenus.isWorkstation("smoker"));
    }

    @Test
    void theOtherBlockWorkstationsAreNamed() {
        for (String station : new String[] {
                "anvil", "beacon", "brewing_stand", "cartography_table", "enchantment",
                "grindstone", "lectern", "loom", "merchant", "smithing", "stonecutter"}) {
            assertTrue(WorkstationMenus.isWorkstation(station), station + " is a workstation");
        }
    }

    @Test
    void everyChestSizeIsNotAWorkstation() {
        for (int rows = 1; rows <= 6; rows++) {
            assertFalse(WorkstationMenus.isWorkstation("generic_9x" + rows));
        }
        assertFalse(WorkstationMenus.isWorkstation("generic_3x3"),
                "a dispenser and a dropper are storage");
    }

    @Test
    void aShulkerBoxAndAHopperAreNotWorkstations() {
        assertFalse(WorkstationMenus.isWorkstation("shulker_box"));
        assertFalse(WorkstationMenus.isWorkstation("hopper"));
    }

    @Test
    void aMenuNobodyNamedIsTreatedAsStorage() {
        assertFalse(WorkstationMenus.isWorkstation("some_mod_crate"),
                "a modded container gets sorted as soon as its slots form a shape");
        assertFalse(WorkstationMenus.isWorkstation(""));
    }

    @Test
    void aCraftingTableWouldOtherwiseLookExactlyLikeAContainer() {
        // The failure this test guards against: a 3x3 grid of slots that accept any
        // item, which is every shape test this mod does, and which is also exactly
        // what a crafting table presents. Shape cannot separate them; the name must.
        List<OwnedSlot> grid = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                grid.add(new OwnedSlot(row * 3 + column, column * 18, row * 18, 0, true, false));
            }
        }

        Optional<SortableArea> chosen = SortableArea.of(grid, -1, -1);

        assertTrue(chosen.isPresent(), "the shape test alone accepts it, which is why the name exists");
        assertTrue(WorkstationMenus.isWorkstation("crafting"), "the name is what refuses it");
    }
}
