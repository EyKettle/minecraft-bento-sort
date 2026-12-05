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
 * choose the destination. The request names the cells; the server checks them and
 * moves the stack in one step, so nothing is ever visible in a cell it does not
 * belong in.
 *
 * <p>The client also sends the layout it is working from. The server cannot compute
 * one: families, compression mode and width policy all live in the player's own file,
 * which a server has no access to and no business reading.
 *
 * @param containerId the menu the client believes is open, re-checked on receipt
 * @param fromCell    where the stack is, as a position inside the container
 * @param toCells     the cells to try, in order
 * @param settings    the layout the client worked from, in the notation the file uses
 */
public record DepositPayload(int containerId, int fromCell, List<Integer> toCells, String settings)
        implements CustomPacketPayload {

    /** The channel this payload travels on. */
    public static final Type<DepositPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("bento-sort", "deposit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DepositPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, DepositPayload::containerId,
                    ByteBufCodecs.VAR_INT, DepositPayload::fromCell,
                    ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), DepositPayload::toCells,
                    ByteBufCodecs.STRING_UTF8, DepositPayload::settings,
                    DepositPayload::new);

    public DepositPayload {
        if (fromCell < 0) {
            throw new IllegalArgumentException("fromCell must not be negative, was " + fromCell);
        }
        toCells = List.copyOf(toCells);
        if (settings == null) {
            throw new IllegalArgumentException("settings must not be null");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** The request this payload carries, as the server checks it. */
    public DepositRequest request() {
        return new DepositRequest(containerId, fromCell, toCells);
    }
}
