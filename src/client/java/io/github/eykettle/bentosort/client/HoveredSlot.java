package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.slots.OwnedSlot;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * Which cell of the sortable area the pointer is over.
 *
 * <p>The screen already tracks the slot the pointer hovers while it draws, and
 * asking it is the right way round: computing the answer here a second time would be
 * a second rule for the same question. The field is protected, so the access widener
 * makes it readable and nothing more.
 *
 * <p>Pointing at the player's own inventory is not pointing at a sortable slot, so
 * such a hover reports no cell. A strip press over the inventory would otherwise
 * rearrange the inventory when the player meant the chest.
 */
final class HoveredSlot {

    private HoveredSlot() {
    }

    /**
     * The cell of the sortable area under the pointer.
     *
     * @return the cell, or a negative number when the pointer is over no sortable slot
     */
    static int cellOf(List<OwnedSlot> sortable, Slot hovered) {
        if (hovered == null) {
            return -1;
        }
        for (int cell = 0; cell < sortable.size(); cell++) {
            if (sortable.get(cell).menuIndex() == hovered.index) {
                return cell;
            }
        }
        return -1;
    }

    /** The slot the screen last reported under the pointer, or null. */
    static Slot hoveredOf(AbstractContainerScreen<?> screen) {
        return screen.hoveredSlot;
    }
}
