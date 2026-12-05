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
        int containerSlots = containerSlotCount(player);
        if (containerSlots < 1) {
            LOGGER.debug("deposit dropped: the open menu has no container slots");
            return;
        }
        DepositService.Result result =
                DepositService.apply(player.containerMenu, request, 0, containerSlots);
        if (result instanceof DepositService.Result.Refused refused) {
            LOGGER.debug("deposit refused: {}", refused.why());
        }
    }

    /**
     * How many menu slots belong to the container, counted by where the player's
     * inventory starts.
     *
     * <p>Counting rather than assuming a number keeps this right for chests, barrels,
     * shulkers, hoppers and dispensers alike. The container's slots come first in every
     * vanilla menu; the player's inventory follows. A menu that put them somewhere else
     * would need this revisited, which is why the mod only offers managed deposit on the
     * menus it can count this way.
     */
    private static int containerSlotCount(ServerPlayer player) {
        var slots = player.containerMenu.slots;
        for (int slot = 0; slot < slots.size(); slot++) {
            if (slots.get(slot).container == player.getInventory()) {
                return slot;
            }
        }
        return slots.size();
    }
}
