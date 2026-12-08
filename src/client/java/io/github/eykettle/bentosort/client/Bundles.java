package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** Keeps bundles and shulker boxes out of the click plan when their guard is enabled. */
final class Bundles {

    private Bundles() {
    }

    static boolean isProtected(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        // Container data alone does not imply a special click, and is also used by furnaces.
        return stack.getItem() instanceof BundleItem
                || stack.getItem() instanceof BlockItem block && block.getBlock() instanceof ShulkerBoxBlock;
    }

    static FrozenCells cellsOf(SortableArea area, AbstractContainerMenu menu, boolean enabled) {
        if (!enabled) {
            return FrozenCells.none();
        }
        int cellCount = area.grid().shape().cellCount();
        List<Integer> frozen = new ArrayList<>();
        for (int cell = 0; cell < cellCount; cell++) {
            if (isProtected(menu.getSlot(area.menuIndexOf(cell)).getItem())) {
                frozen.add(cell);
            }
        }
        return FrozenCells.at(frozen);
    }
}
