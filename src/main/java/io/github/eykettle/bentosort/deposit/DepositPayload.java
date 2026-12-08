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

    private static final StreamCodec<RegistryFriendlyByteBuf, DepositRequest> REQUEST_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, DepositRequest::containerId,
                    ByteBufCodecs.VAR_INT, DepositRequest::fromSlot,
                    ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), DepositRequest::toSlots,
                    DepositRequest::new);

    public static final StreamCodec<RegistryFriendlyByteBuf, DepositPayload> CODEC =
            REQUEST_CODEC.map(DepositPayload::new, DepositPayload::request);

    public DepositPayload(int containerId, int fromSlot, List<Integer> toSlots) {
        this(new DepositRequest(containerId, fromSlot, toSlots));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
