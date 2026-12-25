package io.github.eykettle.bentosort.click;

import static io.github.eykettle.bentosort.fixtures.TestStacks.STONE;
import static io.github.eykettle.bentosort.fixtures.TestStacks.stack;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class GameClicksTest {

    @Test
    void aClickCannotPlaceMoreThanTheContainerWillKeep() {
        ItemStack carried = stack(STONE, 30);
        Slot slot = new Slot(new SimpleContainer(1) {
            @Override
            public int getMaxStackSize(ItemStack stack) {
                return 16;
            }
        }, 0, 0, 0);

        assertFalse(GameClicks.maySend(place(carried), slot, carried, null));
        carried.setCount(16);
        assertTrue(GameClicks.maySend(place(carried), slot, carried, null));
    }

    private static ClickStep place(ItemStack stack) {
        SlotState state = GameClicks.stateOf(stack);
        return new ClickStep(Click.left(0), SlotState.EMPTY, state, state, SlotState.EMPTY);
    }
}
