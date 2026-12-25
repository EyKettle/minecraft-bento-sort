package io.github.eykettle.bentosort.deposit;

import static io.github.eykettle.bentosort.fixtures.TestStacks.GOLD;
import static io.github.eykettle.bentosort.fixtures.TestStacks.IRON;
import static io.github.eykettle.bentosort.fixtures.TestStacks.STONE;
import static io.github.eykettle.bentosort.fixtures.TestStacks.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class DepositServiceTest {

    @Test
    void aSecondMovePlansAgainstTheFirstPredictedMove() {
        Slot one = slot();
        Slot two = slot();
        Slot target = cappedSlot(16);
        one.set(stack(IRON, 10));
        two.set(stack(IRON, 10));

        DepositService.planMove(one, List.of(target)).orElseThrow().apply();
        DepositService.planMove(two, List.of(target)).orElseThrow().apply();

        assertTrue(one.getItem().isEmpty());
        assertEquals(16, target.getItem().getCount());
        assertEquals(4, two.getItem().getCount());
    }

    @Test
    void aContainerSpecificLimitLeavesExcessItemsInTheSource() {
        Slot source = slot();
        source.set(stack(STONE, 30));
        Slot target = new Slot(new SimpleContainer(1) {
            @Override
            public int getMaxStackSize(ItemStack stack) {
                return 16;
            }
        }, 0, 0, 0);

        int room = DepositService.roomIn(target, source.getItem(), target.getItem());
        DepositService.planMove(source, List.of(target)).orElseThrow().apply();

        assertEquals(16, target.getItem().getCount());
        assertEquals(14, source.getItem().getCount());
        assertEquals(16, room);
    }

    @Test
    void planningDoesNotRemoveAnythingFromTheSource() {
        Slot source = slot();
        source.set(stack(STONE, 10));
        Slot target = slot();

        DepositService.planMove(source, List.of(target)).orElseThrow();

        assertEquals(10, source.getItem().getCount());
        assertTrue(target.getItem().isEmpty());
    }

    @Test
    void anEmptySlotStillEnforcesItsPlacementRule() {
        Slot source = slot();
        source.set(stack(STONE, 10));
        Slot output = new Slot(new SimpleContainer(1), 0, 0, 0) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        };

        assertTrue(DepositService.planMove(source, List.of(output)).isEmpty());
    }

    @Test
    void aLaterMoveDoesNotReplaceTheFirstKindOfStack() {
        Slot one = slot();
        Slot two = slot();
        Slot target = slot();
        one.set(stack(IRON, 3));
        two.set(stack(GOLD, 8));
        DepositService.planMove(one, List.of(target)).orElseThrow().apply();

        assertTrue(DepositService.planMove(two, List.of(target)).isEmpty());
        assertSame(IRON, target.getItem().typeHolder());
        assertEquals(8, two.getItem().getCount());
    }

    private static Slot slot() {
        return cappedSlot(64);
    }

    private static Slot cappedSlot(int capacity) {
        return new Slot(new SimpleContainer(1), 0, 0, 0) {
            @Override
            public int getMaxStackSize() {
                return capacity;
            }
        };
    }
}
