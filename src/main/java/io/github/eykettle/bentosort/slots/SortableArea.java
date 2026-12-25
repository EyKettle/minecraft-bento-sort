package io.github.eykettle.bentosort.slots;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The slots of one container of an open menu, as a rectangle a sort may rearrange.
 *
 * <p>A menu holds several containers at once — a chest and the player's own
 * inventory, a furnace and the player's inventory — and a player asking to sort a
 * chest means the chest. So the slots a sort may touch are one container's, not the
 * menu's, and which container that is gets decided before this class is asked.
 *
 * <p>Within that container the shape has to be a rectangle. A column of unrelated
 * slots is refused rather than sorted into a shape the player cannot see.
 *
 * <p>The player's hotbar is left out even when the inventory is the container being
 * sorted: its order is muscle memory, and rearranging it deletes a position the
 * player had learned. The offhand slot is left out too, for a different reason: it is
 * drawn beside the armour slots rather than in the grid, and including it would turn
 * a rectangle into something that is not one.
 */
public final class SortableArea {

    /** The cell numbers a player's inventory keeps for the hotbar. */
    private static final int HOTBAR_CELLS = 9;

    /** The cell the offhand slot holds, drawn beside the armour rather than in the grid. */
    private static final int OFFHAND_CELL = 40;

    /** How many cells a player's inventory has, hotbar included. */
    private static final int PLAYER_INVENTORY_CELLS = 36;

    private final SlotGrid grid;
    private final List<OwnedSlot> slots;

    private SortableArea(SlotGrid grid, List<OwnedSlot> slots) {
        this.grid = grid;
        this.slots = List.copyOf(slots);
    }

    /**
     * The area a sort may touch in one container of this menu.
     *
     * @param slots           every slot of the menu, in menu order
     * @param container       which container is being sorted
     * @param playerContainer the container holding the player's own inventory; a
     *                        negative number when the menu has none
     */
    public static Optional<SortableArea> of(List<OwnedSlot> slots, int container,
            int playerContainer) {
        List<OwnedSlot> sortable = new ArrayList<>();
        Set<Integer> cells = new HashSet<>();
        for (OwnedSlot slot : slots) {
            if (slot.containerId() != container || !slot.takesAnyItem()
                    || !isInTheGrid(slot, container == playerContainer)) {
                continue;
            }
            // Two views of one cell would count its contents twice during a sort.
            if (!cells.add(slot.cell())) {
                return Optional.empty();
            }
            sortable.add(slot);
        }
        if (sortable.isEmpty()) {
            return Optional.empty();
        }
        List<PlacedSlot> placed = new ArrayList<>(sortable.size());
        for (OwnedSlot slot : sortable) {
            placed.add(new PlacedSlot(slot.menuIndex(), slot.x(), slot.y()));
        }
        return SlotGrid.of(placed).map(grid -> new SortableArea(grid, sortable));
    }

    /** Returns a destination only when the screen identifies one external storage grid. */
    public static Optional<SortableArea> externalStorage(OpenedMenu menu, boolean allowUnknown) {
        if (menu.kind() != MenuKind.STORAGE && (menu.kind() != MenuKind.UNKNOWN || !allowUnknown)) {
            return Optional.empty();
        }
        int player = menu.playerContainer();
        if (player < 0) {
            return Optional.empty();
        }
        int[] owners = menu.slots().stream().filter(OwnedSlot::takesAnyItem)
                .mapToInt(OwnedSlot::containerId).filter(owner -> owner != player)
                .distinct().limit(2).toArray();
        if (owners.length != 1) {
            return Optional.empty();
        }
        return of(menu.slots(), owners[0], player);
    }

    /**
     * Which container a player means when they ask to sort the screen they are looking at.
     *
     * <p>Asked once, before anything is collected, so the answer is the same one the
     * collected slots came from. A caller that settled the container itself and then
     * collected by another rule would be answering the question twice.
     *
     * @param slots           every slot of the menu, in menu order
     * @param hovered         the slot under the pointer, or a negative index for none
     * @param playerContainer the container holding the player's own inventory; a
     *                        negative number when the menu has none
     * @param ownInventory    whether this screen is the player's own inventory, where
     *                        the answer cannot be the thing under the pointer: that
     *                        screen also holds a crafting grid, and a player pointing
     *                        at it still means the inventory behind it
     */
    public static int containerMeant(List<OwnedSlot> slots, int hovered, int playerContainer,
            boolean ownInventory) {
        if (ownInventory) {
            return playerContainer;
        }
        for (OwnedSlot slot : slots) {
            if (slot.menuIndex() == hovered) {
                return slot.containerId();
            }
        }
        for (OwnedSlot slot : slots) {
            if (slot.containerId() != playerContainer) {
                return slot.containerId();
            }
        }
        return playerContainer;
    }

    /** The grid the chosen slots form. */
    public SlotGrid grid() {
        return grid;
    }

    /** The chosen slots, in menu order. */
    public List<OwnedSlot> slots() {
        return List.copyOf(slots);
    }

    /** The menu index of the slot drawn at a grid cell. */
    public int menuIndexOf(int cell) {
        return grid.menuIndexAt(cell);
    }

    /**
     * Whether a slot of the player's inventory is part of the grid that gets sorted.
     *
     * <p>The main cells are, the hotbar and the offhand are not, and the armour and
     * body-armour slots are already refused for taking no arbitrary item.
     */
    private static boolean isInTheGrid(OwnedSlot slot, boolean playerInventory) {
        if (!playerInventory) {
            return true;
        }
        int cell = slot.cell();
        return cell >= HOTBAR_CELLS && cell < PLAYER_INVENTORY_CELLS && cell != OFFHAND_CELL;
    }
}
