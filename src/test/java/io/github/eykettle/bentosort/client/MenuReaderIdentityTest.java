package io.github.eykettle.bentosort.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.eykettle.bentosort.fixtures.IdentityStacks;
import io.github.eykettle.bentosort.plan.OpenSortGate;
import io.github.eykettle.bentosort.plan.SlotTarget;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class MenuReaderIdentityTest {
    private static final class Menu extends AbstractContainerMenu {
        Menu(SimpleContainer contents) {
            super(null, 7);
            for (int cell = 0; cell < contents.getContainerSize(); cell++) {
                addSlot(new Slot(contents, cell, cell * 18, 0));
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    @Test
    void componentChangesWithTheSameDisplayAndHashRestartArrivalObservation() {
        ItemStack stack = IdentityStacks.collision(1, 1);
        Menu menu = new Menu(new SimpleContainer(stack));
        MenuReader.Contents before = MenuReader.snapshot(menu);
        stack.set(IdentityStacks.COLLISION, new IdentityStacks.CollisionValue(2));
        MenuReader.Contents after = MenuReader.snapshot(menu);
        assertNotEquals(before, after);
        assertThrows(UnsupportedOperationException.class,
                () -> before.slots().set(0, SlotTarget.SlotState.EMPTY));
        OpenSortGate<MenuReader.Contents> gate = new OpenSortGate<>();
        assertEquals(OpenSortGate.Step.WAIT, gate.advance(before, 2));
        assertEquals(OpenSortGate.Step.WAIT, gate.advance(after, 2));
        assertEquals(OpenSortGate.Step.SORT, gate.advance(after, 2));
    }

    @Test
    void reversedEqualComponentsDoNotRestartArrivalObservation() {
        SimpleContainer contents = new SimpleContainer(IdentityStacks.namedWithCost(false, 1));
        Menu menu = new Menu(contents);
        MenuReader.Contents before = MenuReader.snapshot(menu);
        contents.setItem(0, IdentityStacks.namedWithCost(true, 1));
        MenuReader.Contents after = MenuReader.snapshot(menu);
        assertEquals(before, after);
        OpenSortGate<MenuReader.Contents> gate = new OpenSortGate<>();
        assertEquals(OpenSortGate.Step.WAIT, gate.advance(before, 2));
        assertEquals(OpenSortGate.Step.SORT, gate.advance(after, 2));
    }

    @Test
    void aCursorOnlyComponentChangeIsPartOfTheObservedMenu() {
        Menu menu = new Menu(new SimpleContainer(1));
        menu.setCarried(IdentityStacks.collision(1, 1));
        MenuReader.Contents before = MenuReader.snapshot(menu);
        menu.setCarried(IdentityStacks.collision(2, 1));
        MenuReader.Contents after = MenuReader.snapshot(menu);
        assertEquals(before.slots(), after.slots());
        assertNotEquals(before, after);
        OpenSortGate<MenuReader.Contents> gate = new OpenSortGate<>();
        assertEquals(OpenSortGate.Step.WAIT, gate.advance(before, 2));
        assertEquals(OpenSortGate.Step.WAIT, gate.advance(after, 2));
        assertEquals(OpenSortGate.Step.SORT, gate.advance(after, 2));
    }
}
