package io.github.eykettle.bentosort.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * Which menu slot the pointer is over.
 *
 * <p>The screen already tracks the slot the pointer hovers while it draws, and
 * asking it is the right way round: computing the answer here a second time would be
 * a second rule for the same question. The field is protected, so the access widener
 * makes it readable and nothing more.
 */
final class HoveredSlot {

    private HoveredSlot() {
    }

    static int menuIndexOn(AbstractContainerScreen<?> screen, boolean creativeInventory) {
        return menuIndexOf(screen.hoveredSlot, creativeInventory);
    }

    /** A creative wrapper stores its target's inventory menu index as its container slot. */
    static int menuIndexOf(Slot hovered, boolean creativeInventory) {
        if (hovered == null) {
            return -1;
        }
        return creativeInventory ? hovered.getContainerSlot() : hovered.index;
    }
}
