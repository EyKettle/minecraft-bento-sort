package io.github.eykettle.bentosort.deposit;

import static io.github.eykettle.bentosort.fixtures.TestStacks.GOLD;
import static io.github.eykettle.bentosort.fixtures.TestStacks.IRON;
import static io.github.eykettle.bentosort.fixtures.TestStacks.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class RegionDepositPayloadTest {

    private static final int SOURCE = 0;
    private static final int NEIGHBOR = 1;
    private static final int TARGET = 2;
    private static final int OUTSIDE = 3;
    private static final HashedPatchMap.HashGenerator HASH = component -> {
        throw new AssertionError("the fixture uses stacks without a component patch");
    };

    @Test
    void menuSlotIdsAreReadFromTheWholeRegionInTheChosenWidthPolicy() {
        Menu menu = new Menu();

        assertEquals(List.of(TARGET, NEIGHBOR), menu.neighbors(RegionWidthPolicy.EVEN));
        assertEquals(List.of(4, OUTSIDE, TARGET), menu.neighbors(RegionWidthPolicy.GREEDY));
    }

    @Test
    void anOccupiedOrChangedNeighborInvalidatesAnOtherwiseLegalTarget() {
        Menu menu = new Menu();
        menu.getSlot(NEIGHBOR).set(stack(IRON, 5));
        RegionDepositPayload before = menu.snapshot();

        assertTrue(before.matchesRegion(menu.region(), HASH));
        menu.getSlot(NEIGHBOR).set(stack(IRON, 6));
        assertFalse(before.matchesRegion(menu.region(), HASH));
        menu.getSlot(NEIGHBOR).set(stack(IRON, 5));
        menu.getSlot(OUTSIDE).set(stack(GOLD, 1));
        assertTrue(menu.getSlot(TARGET).getItem().isEmpty());
        assertTrue(before.matchesRegion(menu.region(), HASH));
        menu.getSlot(TARGET).set(stack(GOLD, 1));
        assertFalse(before.matchesRegion(menu.region(), HASH));
    }

    @Test
    void aNewOccupantInAnEmptySiblingIsNotMissed() {
        Menu menu = new Menu();
        RegionDepositPayload before = menu.snapshot();

        assertTrue(before.matchesRegion(menu.region(), HASH));
        menu.getSlot(NEIGHBOR).set(stack(GOLD, 1));

        assertTrue(menu.getSlot(TARGET).getItem().isEmpty());
        assertFalse(before.matchesRegion(menu.region(), HASH));
    }

    @Test
    void aHashForAnUnrelatedSlotCannotReplaceTheMissingNeighbor() {
        Menu menu = new Menu();
        RegionDepositPayload complete = menu.snapshot();
        RegionDepositPayload incomplete = new RegionDepositPayload(complete.prediction(),
                complete.width(), Map.of(OUTSIDE, HashedStack.EMPTY, TARGET, HashedStack.EMPTY));

        assertFalse(incomplete.matchesRegion(menu.region(), HASH));
    }

    @Test
    void negotiatedPayloadRoundTripsTheWidthAndExplicitEmptyNeighbors() {
        RegionDepositPayload original = new Menu().snapshot();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            RegionDepositPayload.CODEC.encode(buffer, original);

            assertEquals(original, RegionDepositPayload.CODEC.decode(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void legacyRequestsKeepTheirWireOrder() {
        var request = new DepositPayload(7, 0, List.of(5, 6));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            DepositPayload.CODEC.encode(buffer, request);
            assertEquals("0700020506", ByteBufUtil.hexDump(buffer));
            assertEquals(request, DepositPayload.CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void predictionDecodingEnforcesItsTargetLimitBeforeReadingSlots() {
        var targets = IntStream.rangeClosed(1, PredictedDepositPayload.MAX_TARGETS + 1)
                .boxed().toList();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            DepositPayload.CODEC.encode(buffer, new DepositPayload(7, 0, targets));

            assertThrows(DecoderException.class, () -> PredictedDepositPayload.CODEC.decode(buffer));
            assertEquals(targets.size() + 1, buffer.readableBytes(),
                    "the target entries, including one two-byte slot id, must remain unread");
        } finally {
            buffer.release();
        }
    }

    private static final class Menu extends AbstractContainerMenu {

        private final SortableArea area;
        private final DepositRequest request;

        private Menu() {
            super(null, 7);
            addSlot(new Slot(new SimpleContainer(1), 0, 0, 100));
            SimpleContainer storage = new SimpleContainer(14);
            List<OwnedSlot> owned = new ArrayList<>();
            for (int cell = 0; cell < 14; cell++) {
                int x = (6 - cell % 7) * 18;
                int y = cell / 7 * 18;
                Slot slot = addSlot(new Slot(storage, cell, x, y));
                owned.add(new OwnedSlot(slot.index, x, y, 1, cell, true));
            }
            area = SortableArea.of(owned, 1, 2).orElseThrow();
            request = new DepositRequest(containerId, SOURCE, List.of(TARGET));
        }

        private List<Slot> region() {
            return DepositService.regionSlots(this, area, request, RegionWidthPolicy.EVEN);
        }

        private List<Integer> neighbors(RegionWidthPolicy width) {
            return DepositService.regionSlots(this, area, request, width).stream()
                    .map(slot -> slot.index).toList();
        }

        private RegionDepositPayload snapshot() {
            Map<Integer, HashedStack> expected = new HashMap<>();
            region().forEach(slot -> expected.put(slot.index, HashedStack.create(slot.getItem(), HASH)));
            var prediction = new PredictedDepositPayload(new DepositPayload(request), getStateId(),
                    HashedStack.EMPTY, Map.of(SOURCE, HashedStack.EMPTY, TARGET, HashedStack.EMPTY));
            return new RegionDepositPayload(prediction, RegionWidthPolicy.EVEN, expected);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            throw new AssertionError("region verification makes no clicks");
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }
}
