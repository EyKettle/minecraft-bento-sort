package io.github.eykettle.bentosort.click;

import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import io.github.eykettle.bentosort.stacks.GameStacks;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Checks only a planned click's live slot and cursor before it crosses the game boundary. */
public final class GameClicks {
    private static final ClickRules NATIVE_RULES =
            new ClickRules(GameStacks::maxStackSize, GameStacks::isBundle);

    private GameClicks() {
    }

    public static SlotState stateOf(ItemStack stack) {
        return stack.isEmpty() ? SlotState.EMPTY
                : new SlotState(GameStacks.keyOf(stack), stack.getCount());
    }

    public static boolean maySend(ClickStep step, Slot slot, ItemStack cursor, Player player) {
        ItemStack current = slot.getItem();
        SlotState slotState = stateOf(current);
        SlotState cursorState = stateOf(cursor);
        if (!slot.isActive() || !step.matchesBefore(slotState, cursorState)
                || !NATIVE_RULES.permits(step.click(), slotState, cursorState)) {
            return false;
        }
        if (!current.isEmpty() && !slot.mayPickup(player)) {
            return false;
        }
        if (!cursor.isEmpty()) {
            if (!slot.mayPlace(cursor)) {
                return false;
            }
            if (step.slotAfter().isOccupied()
                    && step.slotAfter().count() > GameStacks.slotLimit(slot, cursor)) {
                return false;
            }
        }
        return true;
    }

    public static boolean matchesAfter(ClickStep step, Slot slot, ItemStack cursor) {
        return step.matchesAfter(stateOf(slot.getItem()), stateOf(cursor));
    }
}
