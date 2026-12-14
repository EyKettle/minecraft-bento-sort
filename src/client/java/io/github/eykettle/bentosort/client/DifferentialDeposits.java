package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.deposit.WholeDepositPlanner;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositClient;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositSnapshot;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire;
import io.github.eykettle.bentosort.plan.FrozenCells;
import java.util.Optional;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Client ownership and native UI routing for the opt-in complete-stack transfer. */
final class DifferentialDeposits {
    private static Player owner;
    private static WholeDepositClient controller;
    private static AbstractContainerMenu openedMenu;

    private DifferentialDeposits() {
    }

    static void install() {
        ClientPlayNetworking.registerGlobalReceiver(WholeDepositWire.Offer.TYPE, (offer, context) ->
                context.client().execute(() -> {
                    if (controller != null && owner == context.player()) {
                        controller.offered(offer);
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(WholeDepositWire.Reply.TYPE, (reply, context) ->
                context.client().execute(() -> {
                    if (controller != null && owner == context.player()) {
                        controller.replied(reply);
                    }
                }));
        ClientTickEvents.END_CLIENT_TICK.register(DifferentialDeposits::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> discard());
    }

    static boolean quickMove(AbstractContainerScreen<?> screen, Slot source, Runnable original) {
        Minecraft client = Minecraft.getInstance();
        if (!enabled() || !available() || client.player == null || client.gui.screen() != screen
                || screen instanceof CreativeModeInventoryScreen || !source.hasItem()
                || source.container != client.player.getInventory()
                || client.player.containerMenu != screen.getMenu()) {
            return false;
        }
        open(client.player, screen.getMenu());
        return controller.shift(source.index, true, new WholeDepositClient.OperationSettings(
                ModConfig.settings(), ModConfig.depositOptions(), ModConfig.guardBundles()), original);
    }

    private static void tick(Minecraft client) {
        if (client.player != owner) {
            discard();
        }
        Optional<AbstractContainerMenu> menu = currentMenu(client);
        if (menu.isEmpty()) {
            clearScope();
            return;
        }
        if (openedMenu != null && openedMenu != menu.get()) {
            clearScope();
        }
        if (!available()) {
            clearScope();
            return;
        }
        if (enabled()) {
            open(client.player, menu.get());
        } else if (controller != null && controller.idle()) {
            clearScope();
        }
        // Settings captured by already-owned inputs are not rewritten by a later toggle.
        if (controller != null) {
            controller.update();
        }
    }

    private static Optional<AbstractContainerMenu> currentMenu(Minecraft client) {
        if (client.player == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || screen instanceof CreativeModeInventoryScreen
                || client.player.containerMenu != screen.getMenu()) {
            return Optional.empty();
        }
        return Optional.of(screen.getMenu());
    }

    private static boolean enabled() {
        return ModConfig.settings().depositMode() != DepositMode.OFF && ModConfig.depositOptions().differentialSort();
    }

    private static boolean available() {
        return Minecraft.getInstance().getConnection() != null
                && ClientPlayNetworking.canSend(WholeDepositWire.Hello.TYPE)
                && ClientPlayNetworking.canSend(WholeDepositWire.Request.TYPE);
    }

    private static void open(Player player, AbstractContainerMenu menu) {
        if (owner != player) {
            discard();
        }
        if (controller == null) {
            owner = player;
            controller = new WholeDepositClient(player,
                    () -> Minecraft.getInstance().player == player ? player.containerMenu : null,
                    new WholeDepositClient.Transport() {
                        @Override
                        public boolean available() {
                            return DifferentialDeposits.available();
                        }

                        @Override
                        public void hello(WholeDepositWire.Hello hello) {
                            ClientPlayNetworking.send(hello);
                        }

                        @Override
                        public void submit(WholeDepositWire.Request request) {
                            ClientPlayNetworking.send(request);
                        }
                    }, new WholeDepositClient.Protection() {
                        @Override
                        public FrozenCells frozen(WholeDepositSnapshot snapshot, boolean enabled) {
                            return Bundles.cellsOf(snapshot.size(), snapshot::stackAt, enabled);
                        }

                        @Override
                        public boolean protects(ItemStack incoming, boolean enabled) {
                            return enabled && Bundles.isProtected(incoming);
                        }
                    }, new WholeDepositClient.Observer() {
                        @Override
                        public void local(WholeDepositPlanner.Result result) {
                            if (result instanceof WholeDepositPlanner.Result.Capacity) {
                                notice("bento-sort.notice.deposit-capacity");
                            }
                        }

                        @Override
                        public void completed(WholeDepositWire.Reply reply) {
                        }

                        @Override
                        public void cancelled() {
                        }
                    });
        }
        if (openedMenu != menu) {
            clearScope();
            openedMenu = menu;
            controller.open(menu);
        }
    }

    private static void clearScope() {
        try {
            if (controller != null && openedMenu != null) {
                controller.cancel();
            }
        } finally {
            openedMenu = null;
        }
    }

    private static void discard() {
        clearScope();
        controller = null;
        owner = null;
    }

    private static void notice(String key) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.sendOverlayMessage(Component.translatable(key));
        }
    }
}
