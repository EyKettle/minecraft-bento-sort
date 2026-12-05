package io.github.eykettle.bentosort.slots;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Chooses which slots of an open menu a sort may rearrange.
 *
 * <p>A menu holds several containers at once — a chest and the player's own
 * inventory, a furnace and the player's inventory — and a player asking to sort a
 * chest means the chest. So the slots a sort may touch are one container's, not
 * the menu's, and the container is the one holding the cursor when the player has
 * the pointer over a slot; with the pointer over nothing, it is the container that
 * is not the player's.
 *
 * <p>Within that container the shape has to be a rectangle. A hopper or a furnace
 * is a column of unrelated slots, and a grid laid over them would put a strip
 * across two different things; a container that does not form a grid is refused
 * rather than sorted into a shape the player cannot see.
 *
 * <p>The player's hotbar is left out even when the inventory is the container
 * being sorted: its order is muscle memory, and rearranging it deletes a position
 * the player had learned.
 */
public final class SortableArea {

    private final SlotGrid grid;
    private final List<OwnedSlot> slots;

    private SortableArea(SlotGrid grid, List<OwnedSlot> slots) {
        this.grid = grid;
        this.slots = List.copyOf(slots);
    }

    /**
     * The area a sort may touch in this menu.
     *
     * @param slots      every slot of the menu, in menu order
     * @param hovered    the slot under the pointer, or a negative index for none
     * @param playerSlots the slots holding the player's own inventory, hotbar
     *                    included; these are what makes a container "not the
     *                    player's"
     */
    public static Optional<SortableArea> of(List<OwnedSlot> slots, int hovered,
            List<OwnedSlot> playerSlots) {
        Set<Integer> playerContainers = new LinkedHashSet<>();
        for (OwnedSlot slot : playerSlots) {
            playerContainers.add(slot.containerId());
        }
        int chosen = -1;
        for (OwnedSlot slot : slots) {
            if (slot.menuIndex() == hovered) {
                chosen = slot.containerId();
            }
        }
        if (chosen < 0) {
            for (OwnedSlot slot : slots) {
                if (!playerContainers.contains(slot.containerId())) {
                    chosen = slot.containerId();
                    break;
                }
            }
        }
        if (chosen < 0) {
            return Optional.empty();
        }
        List<OwnedSlot> sortable = new ArrayList<>();
        for (OwnedSlot slot : slots) {
            if (slot.containerId() != chosen || !slot.takesAnyItem() || slot.hotbar()) {
                continue;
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

    /** The grid the chosen slots form. */
    public SlotGrid grid() {
        return grid;
    }

    /** The chosen slots, in menu order. */
    public List<OwnedSlot> slots() {
        return slots;
    }

    /** The menu index of the slot drawn at a grid cell. */
    public int menuIndexOf(int cell) {
        return grid.menuIndexAt(cell);
    }
}
