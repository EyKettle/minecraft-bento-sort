package io.github.eykettle.bentosort.deposit;

import io.github.eykettle.bentosort.layout.Region;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.slots.MenuSlots;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import io.github.eykettle.bentosort.stacks.GameStacks;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** An open menu accepting transfers from the player's inventory into one sortable area. */
public final class DepositService {

    private final AbstractContainerMenu menu;
    private final Player player;
    private final SortableArea area;

    private DepositService(AbstractContainerMenu menu, Player player, SortableArea area) {
        this.menu = menu;
        this.player = player;
        this.area = area;
    }

    public static Optional<DepositService> forMenu(AbstractContainerMenu menu, Player player,
            boolean allowUnknown) {
        if (player.containerMenu != menu || player.isSpectator() || player.isDeadOrDying()
                || !menu.stillValid(player)) {
            return Optional.empty();
        }
        return SortableArea.externalStorage(MenuSlots.read(menu, player), allowUnknown)
                .map(area -> new DepositService(menu, player, area));
    }

    public SortableArea area() {
        return area;
    }

    /** The physical slots in each affected strip, including empty and guarded neighbors. */
    public List<Slot> regionSlots(DepositRequest request, RegionWidthPolicy width) {
        return regionSlots(menu, area, request, width);
    }

    static List<Slot> regionSlots(AbstractContainerMenu menu, SortableArea area,
            DepositRequest request, RegionWidthPolicy width) {
        Set<Integer> targets = Set.copyOf(request.toSlots());
        List<Slot> result = new ArrayList<>();
        for (Region region : RegionLayout.of(area.grid().shape(), width).regions()) {
            List<Integer> indices = region.cellIndices().stream().map(area::menuIndexOf).toList();
            if (indices.stream().anyMatch(targets::contains)) {
                indices.stream().map(menu::getSlot).forEach(result::add);
            }
        }
        return List.copyOf(result);
    }

    public boolean acceptsSource(Slot source) {
        return source.index >= 0 && source.index < menu.slots.size()
                && menu.getSlot(source.index) == source && isPlayerSlot(source.index)
                && source.hasItem();
    }

    /** Validates the entire request before preparing any slot writes. */
    public Optional<Move> plan(DepositRequest request) {
        if (request.toSlots().size() > area.grid().shape().cellCount()
                || DepositCheck.refusal(request, menu.containerId, this::isPlayerSlot,
                        this::isTargetSlot, index -> menu.getSlot(index).hasItem()).isPresent()) {
            return Optional.empty();
        }
        Slot source = menu.getSlot(request.fromSlot());
        List<Slot> targets = request.toSlots().stream().map(menu::getSlot).toList();
        return planMove(source, targets);
    }

    private boolean isPlayerSlot(int index) {
        if (index < 0 || index >= menu.slots.size()) {
            return false;
        }
        Slot slot = menu.getSlot(index);
        return slot.container == player.getInventory() && slot.isActive() && !slot.isFake()
                && slot.mayPickup(player);
    }

    private boolean isTargetSlot(int index) {
        return area.slots().stream().mapToInt(OwnedSlot::menuIndex).anyMatch(id -> id == index);
    }

    static Optional<Move> planMove(Slot source, List<Slot> targets) {
        ItemStack stack = source.getItem();
        int remaining = stack.getCount();
        List<SlotChange> changes = new ArrayList<>();
        for (Slot target : targets) {
            int moving = Math.min(remaining, roomIn(target, stack));
            if (moving == 0) {
                continue;
            }
            changes.add(new SlotChange(target,
                    stack.copyWithCount(target.getItem().getCount() + moving)));
            remaining -= moving;
            if (remaining == 0) {
                break;
            }
        }
        if (changes.isEmpty()) {
            return Optional.empty();
        }
        changes.add(new SlotChange(source,
                remaining == 0 ? ItemStack.EMPTY : stack.copyWithCount(remaining)));
        return Optional.of(new Move(stack.copy(), changes));
    }

    /** Space a real click could fill without replacing another item. */
    static int roomIn(Slot target, ItemStack stack) {
        return roomIn(target, stack, target.getItem());
    }

    public static int roomIn(Slot target, ItemStack stack, ItemStack held) {
        if (!target.isActive() || target.isFake() || !target.mayPlace(stack)) {
            return 0;
        }
        if (!held.isEmpty() && !ItemStack.isSameItemSameComponents(held, stack)) {
            return 0;
        }
        return Math.max(0, GameStacks.slotLimit(target, stack) - held.getCount());
    }

    public record SlotChange(Slot slot, ItemStack stack) {
    }

    /** The same, complete set of changes can be predicted or applied by the authority. */
    public record Move(ItemStack sourceBefore, List<SlotChange> changes) {

        public Move {
            changes = List.copyOf(changes);
        }

        public void apply() {
            for (SlotChange change : changes) {
                change.slot().setByPlayer(change.stack());
            }
        }
    }
}
