package io.github.eykettle.bentosort.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.plan.SortRequest;
import io.github.eykettle.bentosort.slots.MenuKind;
import io.github.eykettle.bentosort.slots.OpenedMenu;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import org.junit.jupiter.api.Test;

class ScreenMenuTargetsTest {

    private static final int CATALOGUE = 1;
    private static final int PLAYER = 2;

    private static OpenedMenu inventory() {
        List<OwnedSlot> slots = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(slots.size() + 9, 8 + column * 18, 84 + row * 18,
                        PLAYER, 9 + row * 9 + column, true));
            }
        }
        for (int column = 0; column < 9; column++) {
            slots.add(new OwnedSlot(slots.size() + 9, 8 + column * 18, 142,
                    PLAYER, column, true));
        }
        slots.add(new OwnedSlot(45, 77, 62, PLAYER, 40, true));
        return new OpenedMenu(MenuKind.OWN_INVENTORY, slots, PLAYER);
    }

    private static OpenedMenu creativePicker() {
        return new OpenedMenu(MenuKind.UNKNOWN,
                List.of(new OwnedSlot(0, 9, 18, CATALOGUE, 0, true)), PLAYER);
    }

    @Test
    void nonInventoryCreativeTabsHaveNoManualSortTarget() {
        assertTrue(ScreenMenuTargets.manualSortMenu(creativePicker(), inventory(), true, false, false)
                .isEmpty());
    }

    @Test
    void theCreativeInventoryTabSelectsOnlyThePlayersMainGrid() {
        // Vanilla appends wrappers directly to the picker, leaving every Slot.index at zero.
        List<OwnedSlot> wrappers = new ArrayList<>();
        for (int index = 9; index <= 45; index++) {
            wrappers.add(new OwnedSlot(0, (index % 9) * 18, (index / 9) * 18,
                    PLAYER, index, true));
        }
        OpenedMenu creative = new OpenedMenu(MenuKind.UNKNOWN, wrappers, PLAYER);
        OpenedMenu manual = ScreenMenuTargets.manualSortMenu(creative, inventory(), true, true, false)
                .orElseThrow();
        SortRequest.Aim.Area target = assertInstanceOf(SortRequest.Aim.Area.class,
                SortRequest.aim(manual, -1, true));

        assertEquals(MenuKind.OWN_INVENTORY, manual.kind());
        assertEquals(27, target.area().slots().size());
        assertEquals(9, target.area().menuIndexOf(0));
        assertEquals(35, target.area().menuIndexOf(26));
        assertTrue(target.area().slots().stream().allMatch(slot ->
                slot.containerId() == PLAYER && slot.cell() >= 9 && slot.cell() < 36));
        assertTrue(ScreenMenuTargets.openSortMenu(creative, true)
                .flatMap(opened -> SortableArea.externalStorage(opened, true)).isEmpty());
    }

    @Test
    void aCreativeWrapperPointsToTheMatchingInventoryCellForStripSorting() {
        Slot wrapper = new Slot(new SimpleContainer(46), 35, 0, 0);
        var grid = SortRequest.areaOf(SortRequest.aim(inventory(), -1, false)).orElseThrow().grid();
        assertEquals(26, grid.cellIndexOf(HoveredSlot.menuIndexOf(wrapper, true)));
        assertEquals(-1, grid.cellIndexOf(HoveredSlot.menuIndexOf(wrapper, false)));
        assertEquals(-1, HoveredSlot.menuIndexOf(null, true));
    }

    @Test
    void typingInAnvilOrRecipeSearchHasNoManualSortTarget() {
        OpenedMenu anvil = new OpenedMenu(MenuKind.CRAFTING, inventory().slots(), PLAYER);
        assertTrue(ScreenMenuTargets.manualSortMenu(anvil, inventory(), false, false, true).isEmpty());
    }

    @Test
    void nonCreativeMenusKeepTheirExistingManualAndOpenTargets() {
        OpenedMenu menu = creativePicker();

        assertSame(menu, ScreenMenuTargets.manualSortMenu(menu, inventory(), false, false, false)
                .orElseThrow());
        assertSame(menu, ScreenMenuTargets.openSortMenu(menu, false).orElseThrow());
    }
}
