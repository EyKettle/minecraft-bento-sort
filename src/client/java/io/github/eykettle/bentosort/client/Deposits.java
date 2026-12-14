package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.deposit.DepositFollowUp;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.deposit.DepositPayload;
import io.github.eykettle.bentosort.deposit.DepositPlanner;
import io.github.eykettle.bentosort.deposit.DepositRoute;
import io.github.eykettle.bentosort.deposit.DepositService;
import io.github.eykettle.bentosort.deposit.PredictedDepositPayload;
import io.github.eykettle.bentosort.deposit.RegionDepositPayload;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.sdl.SDLMouse;

/** Routes deposits into storage without taking over withdrawals. */
public final class Deposits {

    private static final DepositFollowUp<AbstractContainerScreen<?>> FOLLOW_UP =
            new DepositFollowUp<>();

    private Deposits() {
    }

    public static void quickMove(AbstractContainerScreen<?> screen, Slot source, Runnable vanilla) {
        if (DifferentialDeposits.quickMove(screen, source, vanilla)) {
            return;
        }
        LayoutSettings settings = ModConfig.settings();
        if (settings.depositMode() == DepositMode.OFF) {
            vanilla.run();
            return;
        }
        Channel channel = Channel.available();
        DepositRoute route = DepositRoute.choose(settings.depositMode(), channel != Channel.NONE);
        if (route == DepositRoute.VANILLA) {
            vanilla.run();
            return;
        }
        Optional<DepositService> view = viewOf(screen, source, settings);
        if (view.isEmpty()) {
            vanilla.run();
            return;
        }
        DepositService service = view.get();
        if (route == DepositRoute.CLIENT) {
            followVanilla(screen, source, service.area(), vanilla);
        } else if (!send(screen.getMenu(), source, service, settings, channel)) {
            vanilla.run();
        }
    }

    /** Preserves the amount Mouse Tweaks can push; only the destination changes. */
    public static Optional<List<Slot>> wheelTargets(AbstractContainerScreen<?> screen, Slot source,
            int count) {
        LayoutSettings settings = ModConfig.settings();
        ItemStack stack = source.getItem();
        if (settings.depositMode() == DepositMode.OFF || count < 1 || count > stack.getCount()) {
            return Optional.empty();
        }
        return viewOf(screen, source, settings).flatMap(view -> {
            var snapshot = DepositSnapshot.read(screen.getMenu(), view.area(), settings, stack,
                    ModConfig.guardBundles());
            return snapshot.plan(count).filter(deposit -> deposit.count() == count)
                    .map(snapshot::targets);
        });
    }

    private static Optional<DepositService> viewOf(AbstractContainerScreen<?> screen, Slot source,
            LayoutSettings settings) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.screen() != screen
                || screen instanceof CreativeModeInventoryScreen
                || source.container != client.player.getInventory() || !source.hasItem()) {
            return Optional.empty();
        }
        return DepositService.forMenu(screen.getMenu(), client.player, settings.sortUnknownMenus())
                .filter(view -> view.acceptsSource(source));
    }

    private static void followVanilla(AbstractContainerScreen<?> screen, Slot source,
            SortableArea area, Runnable vanilla) {
        AbstractContainerMenu menu = screen.getMenu();
        ItemStack stack = source.getItem().copy();
        int before = countIn(menu, area, stack);
        vanilla.run();
        if (countIn(menu, area, stack) > before) {
            FOLLOW_UP.schedule(screen, area);
        }
    }

    private static int countIn(AbstractContainerMenu menu, SortableArea area, ItemStack stack) {
        return area.slots().stream().map(owned -> menu.getSlot(owned.menuIndex()).getItem())
                .filter(held -> ItemStack.isSameItemSameComponents(held, stack))
                .mapToInt(ItemStack::getCount).sum();
    }

    static Optional<SortableArea> readyAfterTransfer(Minecraft client,
            AbstractContainerScreen<?> screen) {
        if (!FOLLOW_UP.isFor(screen)) {
            return Optional.empty();
        }
        AbstractContainerMenu menu = screen.getMenu();
        if (client.player == null || client.player.containerMenu != menu
                || ModConfig.settings().depositMode() != DepositMode.ALWAYS) {
            closed(screen);
            return Optional.empty();
        }
        boolean dragging = (SDLMouse.SDL_GetMouseState(null, null) & SDLMouse.SDL_BUTTON_LMASK) != 0;
        return FOLLOW_UP.takeReady(screen, dragging, !menu.getCarried().isEmpty());
    }

    static void closed(AbstractContainerScreen<?> screen) {
        FOLLOW_UP.close(screen);
    }

    private static boolean send(AbstractContainerMenu menu, Slot source, DepositService service,
            LayoutSettings settings, Channel channel) {
        ItemStack stack = source.getItem().copy();
        var snapshot = DepositSnapshot.read(menu, service.area(), settings, stack,
                ModConfig.guardBundles());
        Optional<DepositPlanner.Deposit> targets = snapshot.plan(stack.getCount());
        if (targets.isEmpty()) {
            return false;
        }
        int limit = channel == Channel.LEGACY ? stack.getCount() : PredictedDepositPayload.MAX_TARGETS;
        List<Integer> indices = snapshot.targets(targets.get()).stream().limit(limit)
                .map(slot -> slot.index).toList();
        DepositPayload payload = new DepositPayload(menu.containerId, source.index, indices);
        Optional<DepositService.Move> move = service.plan(payload.request());
        if (move.isEmpty()) {
            return false;
        }
        if (channel == Channel.LEGACY) {
            ClientPlayNetworking.send(payload);
            return true;
        }
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return false;
        }
        var hash = connection.decoratedHashOpsGenenerator();
        var prediction = PredictedDepositPayload.from(payload, menu.getStateId(), move.get(), hash);
        if (channel == Channel.REGION) {
            var width = settings.widthPolicy();
            var neighbors = service.regionSlots(payload.request(), width);
            ClientPlayNetworking.send(new RegionDepositPayload(prediction, width,
                    snapshot.hashesAt(neighbors, hash)));
        } else {
            ClientPlayNetworking.send(prediction);
        }
        move.get().apply();
        return true;
    }

    private enum Channel {
        REGION, PREDICTED, LEGACY, NONE;

        private static Channel available() {
            if (ClientPlayNetworking.canSend(RegionDepositPayload.TYPE)) {
                return REGION;
            }
            if (ClientPlayNetworking.canSend(PredictedDepositPayload.TYPE)) {
                return PREDICTED;
            }
            return ClientPlayNetworking.canSend(DepositPayload.TYPE) ? LEGACY : NONE;
        }
    }
}
