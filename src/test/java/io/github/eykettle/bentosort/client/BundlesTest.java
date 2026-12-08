package io.github.eykettle.bentosort.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.fixtures.TestStacks;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.Test;

class BundlesTest {

    // Load the vanilla item types without requiring a world to bind their component prototypes.
    private static final ItemStack IRON = TestStacks.stack(TestStacks.IRON, 1);

    @Test
    void aGuardedGridLeavesFurnacesAvailableAndKeepsStorageItemsInPlace() {
        Grid menu = new Grid(List.of(
                containerItem(Items.FURNACE, ItemContainerContents.EMPTY),
                bundle(Items.DYED_BUNDLE.blue(), BundleContents.EMPTY),
                containerItem(Items.BLAST_FURNACE, ItemContainerContents.EMPTY),
                containerItem(Items.DYED_SHULKER_BOX.red(), ItemContainerContents.fromItems(List.of(IRON))),
                containerItem(Items.SMOKER, ItemContainerContents.EMPTY),
                ItemStack.EMPTY));

        assertEquals(List.of(1, 3), frozenIn(menu, true));
    }

    @Test
    void theGuardDoesNotDependOnHowMuchAStorageItemHolds() {
        Grid menu = new Grid(List.of(
                bundle(Items.BUNDLE, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(IRON)))),
                containerItem(Items.SHULKER_BOX, ItemContainerContents.EMPTY),
                IRON, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));

        assertEquals(List.of(0, 1), frozenIn(menu, true));
        assertTrue(frozenIn(menu, false).isEmpty());
    }

    private static List<Integer> frozenIn(Grid menu, boolean guard) {
        SortableArea area = SortableArea.of(menu.owned, 0, -1).orElseThrow();
        var frozen = Bundles.cellsOf(area, menu, guard);
        return IntStream.range(0, menu.slots.size()).filter(frozen::contains).boxed().toList();
    }

    private static ItemStack bundle(Item item, BundleContents contents) {
        return new ItemStack(Holder.direct(item, DataComponentMap.builder()
                .set(DataComponents.BUNDLE_CONTENTS, contents).build()), 1);
    }

    private static ItemStack containerItem(Item item, ItemContainerContents contents) {
        return new ItemStack(Holder.direct(item, DataComponentMap.builder()
                .set(DataComponents.CONTAINER, contents).build()), 1);
    }

    private static final class Grid extends AbstractContainerMenu {

        private final List<OwnedSlot> owned = new ArrayList<>();

        private Grid(List<ItemStack> contents) {
            super(null, 1);
            SimpleContainer container = new SimpleContainer(contents.size());
            for (int cell = 0; cell < contents.size(); cell++) {
                container.setItem(cell, contents.get(cell));
                Slot slot = addSlot(new Slot(container, cell, cell % 3 * 18, cell / 3 * 18));
                owned.add(new OwnedSlot(slot.index, slot.x, slot.y, 0, cell, true));
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }
}
