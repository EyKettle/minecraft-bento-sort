package io.github.eykettle.bentosort.server;

import io.github.eykettle.bentosort.deposit.DepositPayload;
import io.github.eykettle.bentosort.deposit.DepositRequest;
import io.github.eykettle.bentosort.deposit.DepositService;
import io.github.eykettle.bentosort.deposit.PredictedDepositPayload;
import java.util.Optional;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.HashOps;
import net.minecraft.world.inventory.AbstractContainerMenu;

public final class BentoSortServer implements ModInitializer {

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(DepositPayload.TYPE, DepositPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PredictedDepositPayload.TYPE,
                PredictedDepositPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DepositPayload.TYPE,
                (payload, context) -> handle(payload, context.player()));
        ServerPlayNetworking.registerGlobalReceiver(PredictedDepositPayload.TYPE,
                (payload, context) -> handlePrediction(payload, context.player()));
    }

    private static void handle(DepositPayload payload, ServerPlayer player) {
        AbstractContainerMenu menu = player.containerMenu;
        plan(menu, payload.request(), player).ifPresent(move -> {
            move.apply();
            menu.broadcastChanges();
        });
    }

    private static void handlePrediction(PredictedDepositPayload prediction, ServerPlayer player) {
        DepositRequest request = prediction.deposit().request();
        AbstractContainerMenu menu = player.containerMenu;
        if (menu.containerId != request.containerId() || !menu.stillValid(player)) {
            return;
        }
        Optional<DepositService.Move> planned = plan(menu, request, player);
        if (planned.isEmpty() || !prediction.predictsOnlyRequestedSlots()) {
            menu.broadcastFullState();
            return;
        }
        DepositService.Move move = planned.get();
        var hashOps = player.registryAccess().createSerializationContext(HashOps.CRC32C_INSTANCE);
        if (!prediction.expectedSource().matches(move.sourceBefore(),
                component -> component.encodeValue(hashOps).getOrThrow().asInt())) {
            menu.broadcastFullState();
            return;
        }
        applyPrediction(menu, prediction, move);
    }

    static void applyPrediction(AbstractContainerMenu menu,
            PredictedDepositPayload prediction, DepositService.Move move) {
        boolean stale = prediction.stateId() != menu.getStateId();
        menu.suppressRemoteUpdates();
        try {
            move.apply();
            if (!stale) {
                // Compare actual contents with what the client sees, not with the state
                // before its prediction. Even a partial move may need a correction.
                prediction.changedSlots().forEach(menu::setRemoteSlotUnsafe);
            }
        } finally {
            menu.resumeRemoteUpdates();
        }
        if (stale) {
            menu.broadcastFullState();
        } else {
            menu.broadcastChanges();
        }
    }

    private static Optional<DepositService.Move> plan(AbstractContainerMenu menu,
            DepositRequest request, ServerPlayer player) {
        if (menu.containerId != request.containerId()) {
            return Optional.empty();
        }
        return DepositService.forMenu(menu, player, true).flatMap(view -> view.plan(request));
    }
}
