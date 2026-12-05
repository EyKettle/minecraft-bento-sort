package io.github.eykettle.bentosort.slots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Chooses the rectangle of slots a sort may touch out of a whole menu. */
class SortableAreaTest {

    private static final int CHEST = 1;
    private static final int PLAYER = 2;

    /** A chest of 9 by 3 at the usual offsets, with the player's 9 by 4 below it. */
    private static List<OwnedSlot> chestAndPlayer() {
        List<OwnedSlot> slots = new ArrayList<>();
        int index = 0;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(index++, 8 + column * 18, 18 + row * 18, CHEST, true, false));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(index++, 8 + column * 18, 84 + row * 18, PLAYER, true, false));
            }
        }
        for (int column = 0; column < 9; column++) {
            slots.add(new OwnedSlot(index++, 8 + column * 18, 142, PLAYER, true, true));
        }
        return slots;
    }

    private static List<OwnedSlot> playerSlots(List<OwnedSlot> all) {
        List<OwnedSlot> player = new ArrayList<>();
        for (OwnedSlot slot : all) {
            if (slot.containerId() == PLAYER) {
                player.add(slot);
            }
        }
        return player;
    }

    @Test
    void withoutAPointerTheChestIsChosen() {
        List<OwnedSlot> all = chestAndPlayer();
        Optional<SortableArea> area = SortableArea.of(all, -1, playerSlots(all));
        assertTrue(area.isPresent());
        assertEquals(9, area.get().grid().width());
        assertEquals(3, area.get().grid().height());
    }

    @Test
    void thePointerChoosesTheContainerItIsOver() {
        List<OwnedSlot> all = chestAndPlayer();
        int overPlayer = all.get(30).menuIndex();
        Optional<SortableArea> area = SortableArea.of(all, overPlayer, playerSlots(all));
        assertTrue(area.isPresent());
        assertEquals(9, area.get().grid().width());
        assertEquals(3, area.get().grid().height());
        assertEquals(27, area.get().slots().get(0).menuIndex());
    }

    @Test
    void theHotbarIsNeverPartOfTheArea() {
        List<OwnedSlot> all = chestAndPlayer();
        int overHotbar = all.get(all.size() - 1).menuIndex();
        Optional<SortableArea> area = SortableArea.of(all, overHotbar, playerSlots(all));
        assertTrue(area.isPresent());
        assertEquals(27, area.get().slots().size());
        for (OwnedSlot slot : area.get().slots()) {
            assertTrue(slot.menuIndex() < 54, "hotbar slot leaked into the area: " + slot.menuIndex());
        }
    }

    @Test
    void aSlotThatRefusesEveryItemIsLeftOut() {
        List<OwnedSlot> all = chestAndPlayer();
        all.set(4, new OwnedSlot(4, 8 + 4 * 18, 18, CHEST, false, false));
        Optional<SortableArea> area = SortableArea.of(all, -1, playerSlots(all));
        assertTrue(area.isEmpty(), "a chest with a taken slot is not a full rectangle");
    }

    @Test
    void slotsThatDoNotLineUpAreRefused() {
        List<OwnedSlot> slots = new ArrayList<>();
        slots.add(new OwnedSlot(0, 8, 18, CHEST, true, false));
        slots.add(new OwnedSlot(1, 26, 18, CHEST, true, false));
        slots.add(new OwnedSlot(2, 17, 36, CHEST, true, false));
        List<OwnedSlot> player = new ArrayList<>();
        for (int column = 0; column < 9; column++) {
            player.add(new OwnedSlot(3 + column, 8 + column * 18, 84, PLAYER, true, true));
        }
        assertTrue(SortableArea.of(slots, -1, player).isEmpty());
    }

    @Test
    void aSingleColumnIsARectangleAndIsSorted() {
        List<OwnedSlot> slots = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            slots.add(new OwnedSlot(row, 56, 17 + row * 18, CHEST, true, false));
        }
        List<OwnedSlot> player = new ArrayList<>();
        for (int column = 0; column < 9; column++) {
            player.add(new OwnedSlot(3 + column, 8 + column * 18, 84, PLAYER, true, true));
        }
        Optional<SortableArea> area = SortableArea.of(slots, -1, player);
        assertTrue(area.isPresent());
        assertEquals(1, area.get().grid().width());
        assertEquals(3, area.get().grid().height());
    }

    @Test
    void aMenuOfNothingButThePlayerHasNothingToSort() {
        List<OwnedSlot> all = playerSlots(chestAndPlayer());
        assertTrue(SortableArea.of(all, -1, all).isEmpty());
    }
}
