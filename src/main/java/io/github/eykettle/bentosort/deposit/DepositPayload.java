package io.github.eykettle.bentosort.deposit;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * A client asking the server to put a stack where the layout says it belongs.
 *
 * <p>This is sent instead of a plain shift-click, because a plain one lets the server
 * choose the destination. The request names the slots; the server checks them and moves
 * the stack in one step, so nothing is ever visible in a slot it does not belong in.
 *
 * <p>The client works the destination out itself, from the player's own configuration.
 * A server cannot: families, compression mode and width policy live in the player's
 * file, which the server has no access to.
 *
 * @param containerId the menu the client believes is open, re-checked on receipt
 * @param fromSlot    the menu slot holding the stack
 * @param toSlots     the menu slots to fill, in order
 */
public record DepositPayload(int containerId, int fromSlot, List<Integer> toSlots)
        implements CustomPacketPayload {

    /** The channel this payload travels on. */
    public static final Type<DepositPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("bento-sort", "deposit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DepositPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, DepositPayload::containerId,
                    ByteBufCodecs.VAR_INT, DepositPayload::fromSlot,
                    ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), DepositPayload::toSlots,
                    DepositPayload::new);

    public DepositPayload {
        if (fromSlot < 0) {
            throw new IllegalArgumentException("fromSlot must not be negative, was " + fromSlot);
        }
        toSlots = List.copyOf(toSlots);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** The request this payload carries, as the server checks it. */
    public DepositRequest request() {
        return new DepositRequest(containerId, fromSlot, toSlots);
    }
}
