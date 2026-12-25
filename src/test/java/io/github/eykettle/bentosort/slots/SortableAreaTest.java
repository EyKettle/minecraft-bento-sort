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

    /** The cell a player's inventory keeps for the first main cell, below the hotbar. */
    private static final int FIRST_MAIN_CELL = 9;

    /** A chest of 9 by 3 at the usual offsets, with the player's 9 by 4 below it. */
    private static List<OwnedSlot> chestAndPlayer() {
        List<OwnedSlot> slots = new ArrayList<>();
        int index = 0;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(index, 8 + column * 18, 18 + row * 18, CHEST,
                        row * 9 + column, true));
                index++;
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(index, 8 + column * 18, 84 + row * 18, PLAYER,
                        FIRST_MAIN_CELL + row * 9 + column, true));
                index++;
            }
        }
        for (int column = 0; column < 9; column++) {
            slots.add(new OwnedSlot(index, 8 + column * 18, 142, PLAYER, column, true));
            index++;
        }
        return slots;
    }

    /** What a player pointing at a chest slot means, which is the chest. */
    private static Optional<SortableArea> chestOf(List<OwnedSlot> all) {
        return SortableArea.of(all, SortableArea.containerMeant(all, -1, PLAYER, false), PLAYER);
    }

    @Test
    void withoutAPointerTheChestIsChosen() {
        List<OwnedSlot> all = chestAndPlayer();
        Optional<SortableArea> area = chestOf(all);
        assertTrue(area.isPresent());
        assertEquals(9, area.get().grid().width());
        assertEquals(3, area.get().grid().height());
    }

    @Test
    void thePointerChoosesTheContainerItIsOver() {
        List<OwnedSlot> all = chestAndPlayer();
        int overPlayer = all.get(30).menuIndex();
        int chosen = SortableArea.containerMeant(all, overPlayer, PLAYER, false);
        Optional<SortableArea> area = SortableArea.of(all, chosen, PLAYER);
        assertTrue(area.isPresent());
        assertEquals(9, area.get().grid().width());
        assertEquals(3, area.get().grid().height());
        assertEquals(27, area.get().slots().get(0).menuIndex());
    }

    @Test
    void theHotbarIsNeverPartOfTheArea() {
        List<OwnedSlot> all = chestAndPlayer();
        int overHotbar = all.get(all.size() - 1).menuIndex();
        int chosen = SortableArea.containerMeant(all, overHotbar, PLAYER, false);
        Optional<SortableArea> area = SortableArea.of(all, chosen, PLAYER);
        assertTrue(area.isPresent());
        assertEquals(27, area.get().slots().size());
        for (OwnedSlot slot : area.get().slots()) {
            assertTrue(slot.menuIndex() < 54,
                    "hotbar slot leaked into the area: " + slot.menuIndex());
        }
    }

    @Test
    void aSlotThatRefusesEveryItemIsLeftOut() {
        List<OwnedSlot> all = chestAndPlayer();
        all.set(4, new OwnedSlot(4, 8 + 4 * 18, 18, CHEST, 4, false));
        assertTrue(chestOf(all).isEmpty(), "a chest with a taken slot is not a full rectangle");
    }

    @Test
    void slotsThatDoNotLineUpAreRefused() {
        List<OwnedSlot> slots = new ArrayList<>();
        slots.add(new OwnedSlot(0, 8, 18, CHEST, 0, true));
        slots.add(new OwnedSlot(1, 26, 18, CHEST, 1, true));
        slots.add(new OwnedSlot(2, 17, 36, CHEST, 2, true));
        assertTrue(chestOf(slots).isEmpty());
    }

    @Test
    void aSingleColumnIsARectangleAndIsSorted() {
        List<OwnedSlot> slots = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            slots.add(new OwnedSlot(row, 56, 17 + row * 18, CHEST, row, true));
        }
        Optional<SortableArea> area = chestOf(slots);
        assertTrue(area.isPresent());
        assertEquals(1, area.get().grid().width());
        assertEquals(3, area.get().grid().height());
    }

    @Test
    void aMenuOfNothingButThePlayerSortsThePlayersOwnGrid() {
        List<OwnedSlot> all = new ArrayList<>();
        for (OwnedSlot slot : chestAndPlayer()) {
            if (slot.containerId() == PLAYER) {
                all.add(slot);
            }
        }
        Optional<SortableArea> area =
                SortableArea.of(all, SortableArea.containerMeant(all, -1, PLAYER, true), PLAYER);
        assertTrue(area.isPresent(), "the player's own inventory is sortable");
        assertEquals(27, area.get().slots().size(), "the main grid, not the hotbar");
    }

    @Test
    void depositsNeverFallBackToThePlayersGrid() {
        List<OwnedSlot> inventory = chestAndPlayer().stream()
                .filter(slot -> slot.containerId() == PLAYER).toList();
        OpenedMenu opened = new OpenedMenu(MenuKind.UNKNOWN, inventory, PLAYER);

        assertTrue(SortableArea.externalStorage(opened, true).isEmpty());
        assertTrue(SortableArea.of(inventory, PLAYER, PLAYER).isPresent());
    }

    @Test
    void aRecognizedStorageGridIsTheOnlyDestination() {
        OpenedMenu chest = new OpenedMenu(MenuKind.STORAGE, chestAndPlayer(), PLAYER);
        SortableArea area = SortableArea.externalStorage(chest, false).orElseThrow();

        assertEquals(27, area.slots().size());
        assertTrue(area.slots().stream().allMatch(slot -> slot.containerId() == CHEST));
    }

    @Test
    void anUnknownGridStillNeedsThePlayersPermission() {
        OpenedMenu unknown = new OpenedMenu(MenuKind.UNKNOWN, chestAndPlayer(), PLAYER);

        assertTrue(SortableArea.externalStorage(unknown, false).isEmpty());
        assertTrue(SortableArea.externalStorage(unknown, true).isPresent());
    }

    @Test
    void anAmbiguousOrAliasedStorageGridIsNotADepositDestination() {
        List<OwnedSlot> ambiguous = chestAndPlayer();
        ambiguous.add(new OwnedSlot(100, 300, 300, 3, 0, true));
        List<OwnedSlot> aliased = chestAndPlayer();
        OwnedSlot previous = aliased.get(1);
        aliased.set(1, new OwnedSlot(previous.menuIndex(), previous.x(), previous.y(), CHEST, 0,
                true));

        assertTrue(SortableArea.externalStorage(new OpenedMenu(MenuKind.UNKNOWN, ambiguous, PLAYER),
                true).isEmpty());
        assertTrue(SortableArea.externalStorage(new OpenedMenu(MenuKind.STORAGE, aliased, PLAYER),
                true).isEmpty());
        assertTrue(chestOf(aliased).isEmpty(), "manual sorting must not count one cell twice");
    }

    @Test
    void pointingAtTheInventoryScreenMeansTheInventoryBehindItsCraftingGrid() {
        List<OwnedSlot> all = new ArrayList<>(chestAndPlayer());
        all.add(new OwnedSlot(100, 98, 18, 3, 0, true));
        int chosen = SortableArea.containerMeant(all, 100, PLAYER, true);
        assertEquals(PLAYER, chosen, "a crafting grid slot does not make the grid the target");
    }
}
