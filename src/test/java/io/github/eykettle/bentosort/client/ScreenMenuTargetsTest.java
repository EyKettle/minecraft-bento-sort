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
import org.junit.jupiter.api.Test;

class ScreenMenuTargetsTest {

    private static final int CATALOGUE = 1;
    private static final int PLAYER = 2;

    private static OpenedMenu creativePicker() {
        List<OwnedSlot> slots = new ArrayList<>();
        for (int row = 0; row < 5; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(slots.size(), 8 + column * 18, 18 + row * 18,
                        CATALOGUE, row * 9 + column, true));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(slots.size(), 8 + column * 18, 84 + row * 18,
                        PLAYER, 9 + row * 9 + column, true));
            }
        }
        for (int column = 0; column < 9; column++) {
            slots.add(new OwnedSlot(slots.size(), 8 + column * 18, 142,
                    PLAYER, column, true));
        }
        slots.add(new OwnedSlot(slots.size(), 77, 62, PLAYER, 40, true));
        return new OpenedMenu(MenuKind.UNKNOWN, slots, PLAYER);
    }

    @Test
    void nonInventoryCreativeTabsHaveNoManualSortTarget() {
        assertTrue(ScreenMenuTargets.manualSortMenu(creativePicker(), true, false).isEmpty());
    }

    @Test
    void theCreativeInventoryTabSelectsOnlyThePlayersMainGrid() {
        OpenedMenu creative = creativePicker();
        OpenedMenu manual = ScreenMenuTargets.manualSortMenu(creative, true, true).orElseThrow();
        SortRequest.Aim.Area target = assertInstanceOf(SortRequest.Aim.Area.class,
                SortRequest.aim(manual, -1, true));

        assertEquals(MenuKind.OWN_INVENTORY, manual.kind());
        assertEquals(27, target.area().slots().size());
        assertTrue(target.area().slots().stream().allMatch(slot ->
                slot.containerId() == PLAYER && slot.cell() >= 9 && slot.cell() < 36));
        assertTrue(ScreenMenuTargets.openSortMenu(creative, true)
                .flatMap(opened -> SortableArea.externalStorage(opened, true)).isEmpty());
    }

    @Test
    void nonCreativeMenusKeepTheirExistingManualAndOpenTargets() {
        OpenedMenu menu = creativePicker();

        assertSame(menu, ScreenMenuTargets.manualSortMenu(menu, false, false).orElseThrow());
        assertSame(menu, ScreenMenuTargets.openSortMenu(menu, false).orElseThrow());
    }
}
