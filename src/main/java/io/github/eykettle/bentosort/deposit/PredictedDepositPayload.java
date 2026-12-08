package io.github.eykettle.bentosort.deposit;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The negotiated deposit channel for peers that reconcile client predictions. */
public record PredictedDepositPayload(DepositPayload deposit, int stateId,
        HashedStack expectedSource, Map<Integer, HashedStack> changedSlots)
        implements CustomPacketPayload {

    public static final int MAX_TARGETS = 127;

    public static final Type<PredictedDepositPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("bento-sort", "predicted_deposit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PredictedDepositPayload> CODEC =
            StreamCodec.composite(
                    DepositPayload.limitedTo(MAX_TARGETS), PredictedDepositPayload::deposit,
                    ByteBufCodecs.VAR_INT, PredictedDepositPayload::stateId,
                    HashedStack.STREAM_CODEC, PredictedDepositPayload::expectedSource,
                    ByteBufCodecs.map(HashMap::new, ByteBufCodecs.VAR_INT,
                            HashedStack.STREAM_CODEC, MAX_TARGETS + 1),
                    PredictedDepositPayload::changedSlots,
                    PredictedDepositPayload::new);

    public PredictedDepositPayload {
        changedSlots = Map.copyOf(changedSlots);
    }

    public static PredictedDepositPayload from(DepositPayload deposit, int stateId,
            DepositService.Move move, HashedPatchMap.HashGenerator hash) {
        Map<Integer, HashedStack> changed = new HashMap<>();
        for (DepositService.SlotChange change : move.changes()) {
            changed.put(change.slot().index, HashedStack.create(change.stack(), hash));
        }
        return new PredictedDepositPayload(deposit, stateId,
                HashedStack.create(move.sourceBefore(), hash), changed);
    }

    public boolean predictsOnlyRequestedSlots() {
        DepositRequest request = deposit.request();
        return changedSlots.containsKey(request.fromSlot()) && changedSlots.size() > 1
                && changedSlots.keySet().stream().allMatch(index -> index == request.fromSlot()
                        || request.toSlots().contains(index));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
