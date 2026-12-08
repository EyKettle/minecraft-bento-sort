package io.github.eykettle.bentosort.server;

import static io.github.eykettle.bentosort.fixtures.TestStacks.IRON;
import static io.github.eykettle.bentosort.fixtures.TestStacks.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.deposit.DepositPayload;
import io.github.eykettle.bentosort.deposit.DepositService;
import io.github.eykettle.bentosort.deposit.PredictedDepositPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.RemoteSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class DepositPredictionTest {

    private static final HashedPatchMap.HashGenerator HASH = component -> {
        throw new AssertionError("the fixture uses stacks without a component patch");
    };

    @Test
    void acceptedPartialMoveCorrectsBothTheSourceAndTheUnfilledTarget() {
        Menu menu = new Menu();
        Updates updates = new Updates(menu);
        PredictedDepositPayload prediction = predictedMove(menu, menu.getStateId());
        DepositService.Move actual = move(menu, 16, 64, 0);

        BentoSortServer.reconcilePrediction(menu, prediction, Optional.of(actual));

        assertEquals(Map.of(0, 16, 2, 0), updates.slots);
    }

    @Test
    void matchingPredictionDoesNotReplayAnOlderSnapshot() {
        Menu menu = new Menu();
        Updates updates = new Updates(menu);
        PredictedDepositPayload prediction = predictedMove(menu, menu.getStateId());

        BentoSortServer.reconcilePrediction(menu, prediction, Optional.of(move(menu, 0, 64, 16)));

        assertTrue(updates.slots.isEmpty());
        assertTrue(updates.fullStates.isEmpty());
    }

    @Test
    void stalePredictionGetsAnAuthoritativeMenuIncludingItsOwnMove() {
        Menu menu = new Menu();
        Updates updates = new Updates(menu);
        PredictedDepositPayload prediction = predictedMove(menu, menu.getStateId());
        menu.incrementStateId();

        BentoSortServer.reconcilePrediction(menu, prediction, Optional.of(move(menu, 16, 64, 0)));

        assertEquals(List.of(16, 64, 0), updates.fullStates);
    }

    @Test
    void aRefusedPredictionSynchronizesWithoutMovingTheSourceOrTargets() {
        Menu menu = new Menu();
        Updates updates = new Updates(menu);
        PredictedDepositPayload prediction = predictedMove(menu, menu.getStateId());

        BentoSortServer.reconcilePrediction(menu, prediction, Optional.empty());

        assertEquals(List.of(32, 48, 0), updates.fullStates);
        assertEquals(List.of(32, 48, 0), menu.slots.stream()
                .map(slot -> slot.getItem().getCount()).toList());
        assertTrue(updates.slots.isEmpty());
    }

    private static PredictedDepositPayload predictedMove(Menu menu, int state) {
        return PredictedDepositPayload.from(new DepositPayload(menu.containerId, 0, List.of(1, 2)),
                state, move(menu, 0, 64, 16), HASH);
    }

    private static DepositService.Move move(Menu menu, int source, int first, int second) {
        return new DepositService.Move(menu.getSlot(0).getItem().copy(), List.of(
                new DepositService.SlotChange(menu.getSlot(1), iron(first)),
                new DepositService.SlotChange(menu.getSlot(2), iron(second)),
                new DepositService.SlotChange(menu.getSlot(0), iron(source))));
    }

    private static ItemStack iron(int count) {
        return stack(IRON, count);
    }

    private static final class Menu extends AbstractContainerMenu {

        private Menu() {
            super(null, 1);
            SimpleContainer storage = new SimpleContainer(3);
            for (int i = 0; i < 3; i++) {
                addSlot(new Slot(storage, i, i * 18, 0));
            }
            getSlot(0).set(iron(32));
            getSlot(1).set(iron(48));
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            throw new AssertionError("predictions do not send vanilla clicks");
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    private static final class Updates implements ContainerSynchronizer {

        private final Map<Integer, Integer> slots = new HashMap<>();
        private List<Integer> fullStates;

        private Updates(Menu menu) {
            menu.setSynchronizer(this);
            fullStates = List.of();
        }

        @Override
        public void sendInitialData(AbstractContainerMenu menu, List<ItemStack> stacks,
                ItemStack carried, int[] data) {
            fullStates = stacks.stream().map(ItemStack::getCount).toList();
        }

        @Override
        public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {
            slots.put(slot, stack.getCount());
        }

        @Override
        public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {
            throw new AssertionError("a deposit must not touch the cursor");
        }

        @Override
        public void sendDataChange(AbstractContainerMenu menu, int slot, int value) {
            throw new AssertionError("the fixture has no data slots");
        }

        @Override
        public RemoteSlot createSlot() {
            return new RemoteSlot.Synchronized(HASH);
        }
    }
}
