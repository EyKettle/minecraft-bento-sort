package io.github.eykettle.bentosort.deposit;

import java.util.List;
import java.util.Optional;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Where a deposit lands on the server: the check, then the move.
 *
 * <p>Nothing a client sends is trusted here; {@link DepositCheck} decides whether the
 * request describes a move this menu allows. What is left is the mechanics of moving
 * it, which is the same on both sides because it only touches slots.
 *
 * <p>A deposit moves whole stacks. The cells it fills are the ones the client worked
 * out, and the count that does not fit stays where it was, so a partial deposit leaves
 * the remainder in the slot the player clicked rather than scattering it.
 */
public final class DepositService {

    private DepositService() {
    }

    /** What happened, so the client can be told only when there is something to say. */
    public sealed interface Result {

        /** The stack moved. */
        record Moved(int count) implements Result {
        }

        /** The request was not one this menu allows, or nowhere could take the stack. */
        record Refused(String why) implements Result {
        }
    }

    /**
     * Moves the stack at the request's source into the slots it names.
     *
     * <p>Which half a slot belongs to is read from the slot's own container rather than
     * from its position in the menu. Position happens to work for the vanilla menus — the
     * container's slots come first — but the fact being asked for is ownership, and the
     * slot already carries it.
     *
     * @param menu     the menu the player has open
     * @param request  what the client asked for
     * @param player   whose inventory is the source half
     */
    public static Result apply(AbstractContainerMenu menu, DepositRequest request, Player player) {
        Inventory inventory = player.getInventory();
        Optional<String> refusal = DepositCheck.refusal(request, menu.containerId,
                slot -> menu.getSlot(slot).container == inventory,
                slot -> menu.getSlot(slot).container != inventory,
                slot -> menu.getSlot(slot).hasItem());
        if (refusal.isPresent()) {
            return new Result.Refused(refusal.get());
        }
        Slot source = menu.getSlot(request.fromSlot());
        ItemStack moving = source.getItem();
        int moved = fill(menu, request.toSlots(), moving);
        if (moved == 0) {
            return new Result.Refused("nowhere to put it");
        }
        source.setChanged();
        return new Result.Moved(moved);
    }

    /**
     * Puts as much of the stack into the named slots as they will take.
     *
     * @return how many items moved, which is zero when every slot was already full
     */
    private static int fill(AbstractContainerMenu menu, List<Integer> slots, ItemStack stack) {
        int moved = 0;
        for (int menuSlot : slots) {
            if (stack.isEmpty()) {
                break;
            }
            moved += merge(menu.getSlot(menuSlot), stack);
        }
        return moved;
    }

    /**
     * Moves what this slot can take from the stack, and shrinks the stack by that much.
     *
     * <p>A slot holding something else is left alone: the request named slots the layout
     * assigned to this stack, and a disagreement about what lives there means one side
     * is out of date. Leaving the item where the player can see it beats pushing
     * another item out of its slot to make room.
     */
    private static int merge(Slot target, ItemStack stack) {
        ItemStack held = target.getItem();
        if (!held.isEmpty() && !ItemStack.isSameItemSameComponents(held, stack)) {
            return 0;
        }
        int capacity = held.isEmpty() ? stack.getMaxStackSize() : target.getMaxStackSize(held);
        int room = capacity - held.getCount();
        if (room <= 0) {
            return 0;
        }
        int moving = Math.min(room, stack.getCount());
        target.setByPlayer(held.isEmpty()
                ? stack.copyWithCount(moving)
                : held.copyWithCount(held.getCount() + moving));
        stack.shrink(moving);
        return moving;
    }
}
