package io.github.eykettle.bentosort.server;

import io.github.eykettle.bentosort.deposit.DepositPayload;
import io.github.eykettle.bentosort.deposit.DepositRequest;
import io.github.eykettle.bentosort.deposit.DepositService;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The server half of managed deposit.
 *
 * <p>It exists for one message: a client naming the slots a stack should go to. The
 * client cannot take that route by itself because a shift-click lets the server choose
 * the destination, so the request arrives here and the server chooses instead — from the
 * client's answer, after checking that the answer describes something this player may do.
 *
 * <p>Loading this class does not load any client class, and the client half does not need
 * this one to be present: a client talking to a server without it takes the other route.
 * That is what lets the mod load on a dedicated server, and why nothing here may reach
 * for rendering or input.
 */
public final class BentoSortServer implements ModInitializer {

    private static final Logger LOGGER = LoggerFactory.getLogger("bento-sort");

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(DepositPayload.TYPE, DepositPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DepositPayload.TYPE,
                (payload, context) -> context.server().execute(
                        () -> handle(payload, context.player())));
    }

    /**
     * Carries out one deposit, or drops it.
     *
     * <p>The work runs on the server thread, which is why the receiver hops to it first:
     * the payload arrives on a network thread, and nothing here may touch a menu off the
     * thread that owns it.
     */
    private static void handle(DepositPayload payload, ServerPlayer player) {
        DepositRequest request = payload.request();
        DepositService.Result result =
                DepositService.apply(player.containerMenu, request, player);
        if (result instanceof DepositService.Result.Refused refused) {
            LOGGER.debug("deposit refused: {}", refused.why());
        }
    }
}
