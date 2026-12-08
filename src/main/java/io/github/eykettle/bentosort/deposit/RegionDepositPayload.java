package io.github.eykettle.bentosort.deposit;

import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;

/** Extends a prediction with the original contents of each entire destination region. */
public record RegionDepositPayload(PredictedDepositPayload prediction, RegionWidthPolicy width,
        Map<Integer, HashedStack> expectedRegion) implements CustomPacketPayload {

    private static final int MAX_REGION_SLOTS =
            PredictedDepositPayload.MAX_TARGETS * RegionLayout.PREFERRED_REGION_WIDTH;

    public static final Type<RegionDepositPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("bento-sort", "region_deposit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RegionDepositPayload> CODEC =
            StreamCodec.composite(
                    PredictedDepositPayload.CODEC, RegionDepositPayload::prediction,
                    ByteBufCodecs.stringUtf8(16).map(RegionWidthPolicy::valueOf, RegionWidthPolicy::name),
                    RegionDepositPayload::width,
                    ByteBufCodecs.map(HashMap::new, ByteBufCodecs.VAR_INT,
                            HashedStack.STREAM_CODEC, MAX_REGION_SLOTS),
                    RegionDepositPayload::expectedRegion,
                    RegionDepositPayload::new);

    public RegionDepositPayload {
        expectedRegion = Map.copyOf(expectedRegion);
    }

    public boolean matchesRegion(List<Slot> actual, HashedPatchMap.HashGenerator hash) {
        if (actual.isEmpty() || expectedRegion.size() != actual.size()) {
            return false;
        }
        for (Slot slot : actual) {
            HashedStack expected = expectedRegion.get(slot.index);
            if (expected == null || !expected.matches(slot.getItem(), hash)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
