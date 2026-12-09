package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.slots.SlotGrid;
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
 * <p>A hover outside the selected grid reports no cell. The selected grid, not
 * the menu's registration order, owns the conversion.
 */
final class HoveredSlot {

    private HoveredSlot() {
    }

    /**
     * The cell of the sortable area under the pointer.
     *
     * @return the cell, or a negative number when the pointer is over no sortable slot
     */
    static int cellOf(SlotGrid grid, Slot hovered) {
        return hovered == null ? -1 : grid.cellIndexOf(hovered.index);
    }

    /** The slot the screen last reported under the pointer, or null. */
    static Slot hoveredOf(AbstractContainerScreen<?> screen) {
        return screen.hoveredSlot;
    }
}
