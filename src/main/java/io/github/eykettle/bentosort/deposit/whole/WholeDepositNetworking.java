package io.github.eykettle.bentosort.deposit.whole;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Registers the optional authoritative path without replacing the existing deposit channels. */
public final class WholeDepositNetworking {
    private WholeDepositNetworking() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(WholeDepositWire.Hello.TYPE, WholeDepositWire.Hello.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(WholeDepositWire.Request.TYPE, WholeDepositWire.Request.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(WholeDepositWire.Offer.TYPE, WholeDepositWire.Offer.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(WholeDepositWire.Reply.TYPE, WholeDepositWire.Reply.CODEC);
        Map<ServerGamePacketListenerImpl, Peer> peers = new IdentityHashMap<>();
        // The object-based Fabric receiver runs on the server thread, as do these native operations.
        ServerPlayNetworking.registerGlobalReceiver(WholeDepositWire.Hello.TYPE, (hello, context) -> {
            ServerPlayer player = context.player();
            if (!canReply(player)) {
                return;
            }
            Peer peer = peers.computeIfAbsent(player.connection, Peer::new);
            peer.check();
            ServerPlayNetworking.send(player, peer.service.hello(hello));
        });
        ServerPlayNetworking.registerGlobalReceiver(WholeDepositWire.Request.TYPE, (request, context) -> {
            ServerPlayer player = context.player();
            if (!canReply(player)) {
                return;
            }
            Peer peer = peers.get(player.connection);
            WholeDepositWire.Reply reply;
            if (peer == null) {
                reply = new WholeDepositWire.Reply(request.containerId(), request.epoch(), request.sequence(),
                        request.sourceSlot(), WholeDepositWire.Status.STALE_SESSION, Optional.empty());
            } else {
                peer.check();
                reply = peer.service.apply(request);
            }
            ServerPlayNetworking.send(player, reply);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (Peer peer : peers.values()) {
                if (peer.player.level().getServer() == server) {
                    peer.check();
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Peer peer = peers.remove(handler);
            if (peer != null) {
                peer.service.close();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server ->
                peers.values().removeIf(peer -> peer.player.level().getServer() == server));
    }

    private static boolean canReply(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, WholeDepositWire.Offer.TYPE)
                && ServerPlayNetworking.canSend(player, WholeDepositWire.Reply.TYPE);
    }

    private static final class Peer {
        private final ServerGamePacketListenerImpl connection;
        private ServerPlayer player;
        private WholeDepositServer service;
        private AbstractContainerMenu menu;

        private Peer(ServerGamePacketListenerImpl connection) {
            this.connection = connection;
            player = connection.player;
            service = new WholeDepositServer(player);
            menu = player.containerMenu;
        }

        private void check() {
            if (player != connection.player) {
                service.close();
                player = connection.player;
                service = new WholeDepositServer(player);
                menu = player.containerMenu;
            } else if (menu != player.containerMenu) {
                service.close();
                menu = player.containerMenu;
            }
        }
    }
}
