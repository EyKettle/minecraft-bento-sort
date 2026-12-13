package io.github.eykettle.bentosort.deposit.whole;

import io.github.eykettle.bentosort.deposit.WholeDepositPlanner;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import io.github.eykettle.bentosort.stacks.GameStacks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** One native read set, with captured slot semantics and no live reads during planning. */
public final class WholeDepositSnapshot {
    private final WholeDepositView view;
    private final WholeDepositWire.Stock stock;
    private final List<ItemStack> nativeCells;
    private final List<Integer> slots;
    private final List<SlotState> cells;
    private final SlotState incoming;
    private final Map<StackKey, Integer> limits;
    private final List<WholeDepositPlanner.SlotPolicy> policies;

    private WholeDepositSnapshot(WholeDepositView view, Player player, int sourceSlot) {
        this.view = view;
        stock = view.read(sourceSlot);
        nativeCells = stock.cells();
        slots = view.slots();
        List<SlotState> states = new ArrayList<>();
        Map<StackKey, ItemStack> kinds = new HashMap<>();
        for (ItemStack stack : nativeCells) {
            states.add(capture(stack, kinds));
        }
        cells = List.copyOf(states);
        incoming = capture(stock.source(), kinds);
        Map<StackKey, Integer> maximums = new HashMap<>();
        for (StackKey kind : kinds.keySet()) {
            maximums.put(kind, GameStacks.maxStackSize(kind));
        }
        limits = Map.copyOf(maximums);
        List<WholeDepositPlanner.SlotPolicy> captured = new ArrayList<>();
        for (int cell = 0; cell < cells.size(); cell++) {
            Slot slot = view.storage(cell);
            Map<StackKey, Integer> accepted = new HashMap<>();
            for (Map.Entry<StackKey, ItemStack> entry : kinds.entrySet()) {
                ItemStack stack = entry.getValue();
                accepted.put(entry.getKey(), slot.mayPlace(stack)
                        ? Math.min(stack.getMaxStackSize(), slot.getMaxStackSize(stack)) : 0);
            }
            Map<StackKey, Integer> counts = Map.copyOf(accepted);
            captured.add(new WholeDepositPlanner.SlotPolicy(true, slot.mayPickup(player),
                    kind -> counts.getOrDefault(kind, 0)));
        }
        policies = List.copyOf(captured);
    }

    public static Optional<WholeDepositSnapshot> read(AbstractContainerMenu menu,
            Player player, int sourceSlot) {
        Objects.requireNonNull(menu, "menu");
        Objects.requireNonNull(player, "player");
        if (player.containerMenu != menu) {
            return Optional.empty();
        }
        Optional<WholeDepositView> opened = WholeDepositView.open(menu, player);
        if (opened.isEmpty() || opened.get().source(sourceSlot).isEmpty()
                || !menu.getCarried().isEmpty()
                || !opened.get().source(sourceSlot).orElseThrow().mayPickup(player)) {
            return Optional.empty();
        }
        return Optional.of(new WholeDepositSnapshot(opened.get(), player, sourceSlot));
    }

    private static SlotState capture(ItemStack stack, Map<StackKey, ItemStack> kinds) {
        if (stack.isEmpty()) {
            return SlotState.EMPTY;
        }
        StackKey kind = GameStacks.keyOf(stack);
        kinds.putIfAbsent(kind, stack);
        return new SlotState(kind, stack.getCount());
    }

    public int size() {
        return cells.size();
    }

    public ItemStack stackAt(int cell) {
        return nativeCells.get(cell).copy();
    }

    public ItemStack incoming() {
        return stock.source();
    }

    public WholeDepositWire.Stock stock() {
        return stock;
    }

    public List<Integer> slots() {
        return slots;
    }

    boolean sameStructure(WholeDepositView expected) {
        return view.sameStructure(expected);
    }

    public WholeDepositPlanner.Input input(LayoutSettings settings, FrozenCells frozen,
            boolean protectArrival) {
        return new WholeDepositPlanner.Input(new ContainerShape(9, size() / 9),
                settings, frozen, cells, incoming, limits, policies,
                kind -> protectArrival && kind.equals(incoming.item()));
    }
}
