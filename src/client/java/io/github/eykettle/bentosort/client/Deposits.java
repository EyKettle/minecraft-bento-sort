package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.deposit.DepositFollowUp;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.deposit.DepositPayload;
import io.github.eykettle.bentosort.deposit.DepositPlanner;
import io.github.eykettle.bentosort.deposit.DepositRoute;
import io.github.eykettle.bentosort.deposit.DepositService;
import io.github.eykettle.bentosort.deposit.PredictedDepositPayload;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
        LayoutSettings settings = ModConfig.settings();
        boolean predicts = ClientPlayNetworking.canSend(PredictedDepositPayload.TYPE);
        DepositRoute route = DepositRoute.choose(settings.depositMode(),
                predicts || ClientPlayNetworking.canSend(DepositPayload.TYPE));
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
        } else if (!send(screen.getMenu(), source, service, settings, predicts)) {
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
            List<Slot> targets = planTargets(screen.getMenu(), view.area(), settings, stack, count);
            int room = targets.stream().mapToInt(slot -> DepositService.roomIn(slot, stack)).sum();
            return room >= count ? Optional.of(targets) : Optional.empty();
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
            LayoutSettings settings, boolean predicts) {
        ItemStack stack = source.getItem();
        int limit = predicts ? Math.min(stack.getCount(), PredictedDepositPayload.MAX_TARGETS)
                : stack.getCount();
        List<Integer> indices = planTargets(menu, service.area(), settings, stack, stack.getCount())
                .stream().limit(limit).map(slot -> slot.index).toList();
        if (indices.isEmpty()) {
            return false;
        }
        DepositPayload payload = new DepositPayload(menu.containerId, source.index, indices);
        Optional<DepositService.Move> move = service.plan(payload.request());
        if (move.isEmpty()) {
            return false;
        }
        if (!predicts) {
            ClientPlayNetworking.send(payload);
            return true;
        }
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return false;
        }
        var prediction = PredictedDepositPayload.from(payload, menu.getStateId(), move.get(),
                connection.decoratedHashOpsGenenerator());
        ClientPlayNetworking.send(prediction);
        move.get().apply();
        return true;
    }

    private static List<Slot> planTargets(AbstractContainerMenu menu, SortableArea area,
            LayoutSettings settings, ItemStack stack, int count) {
        List<SlotTarget.SlotState> cells = MenuReader.contents(area, menu);
        Map<StackKey, Integer> limits = new HashMap<>();
        for (int cell = 0; cell < cells.size(); cell++) {
            if (cells.get(cell).isOccupied()) {
                ItemStack held = menu.getSlot(area.menuIndexOf(cell)).getItem();
                limits.putIfAbsent(cells.get(cell).item(), held.getMaxStackSize());
            }
        }
        StackKey key = Stacks.keyOf(stack);
        limits.put(key, stack.getMaxStackSize());
        return DepositPlanner.cellsFor(cells, area.grid().shape(), settings, key, count,
                        limits::get, Bundles.cellsOf(area, menu, ModConfig.guardBundles()))
                .orElseGet(List::of).stream().map(area::menuIndexOf).map(menu::getSlot)
                .filter(slot -> DepositService.roomIn(slot, stack) > 0).toList();
    }
}
