package io.github.eykettle.bentosort.deposit;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The deposit channel shared with peers that do not reconcile predictions. */
public record DepositPayload(DepositRequest request) implements CustomPacketPayload {

    public static final Type<DepositPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("bento-sort", "deposit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DepositPayload> CODEC =
            codecWithTargets(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()));

    static StreamCodec<RegistryFriendlyByteBuf, DepositPayload> limitedTo(int targets) {
        return codecWithTargets(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(targets)));
    }

    private static StreamCodec<RegistryFriendlyByteBuf, DepositPayload> codecWithTargets(
            StreamCodec<? super RegistryFriendlyByteBuf, List<Integer>> targets) {
        StreamCodec<RegistryFriendlyByteBuf, DepositRequest> request = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, DepositRequest::containerId,
                ByteBufCodecs.VAR_INT, DepositRequest::fromSlot,
                targets, DepositRequest::toSlots,
                DepositRequest::new);
        return request.map(DepositPayload::new, DepositPayload::request);
    }

    public DepositPayload(int containerId, int fromSlot, List<Integer> toSlots) {
        this(new DepositRequest(containerId, fromSlot, toSlots));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
