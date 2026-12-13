package io.github.eykettle.bentosort.deposit.whole;

import io.github.eykettle.bentosort.slots.MenuSlots;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** The known native menu, its real addresses, and the scope a session owns. */
final class WholeDepositView {
    private final AbstractContainerMenu menu;
    private final Player player;
    private final Container container;
    private final List<Slot> storage;
    private final List<Slot> inventory;
    private final List<Integer> slots;
    private final List<BlockEntity> entities;
    private final List<Object> backings;

    private WholeDepositView(AbstractContainerMenu menu, Player player, Container container,
            List<Slot> storage, List<Slot> inventory, List<Integer> slots,
            List<BlockEntity> entities, List<Object> backings) {
        this.menu = menu;
        this.player = player;
        this.container = container;
        this.storage = List.copyOf(storage);
        this.inventory = List.copyOf(inventory);
        this.slots = List.copyOf(slots);
        this.entities = List.copyOf(entities);
        this.backings = List.copyOf(backings);
    }

    static Optional<WholeDepositView> open(AbstractContainerMenu menu, Player player) {
        if (menu.getClass() != ChestMenu.class || player.isSpectator()
                || player.getInventory().getClass() != Inventory.class
                || player.getInventory().getNonEquipmentItems().size() != 36) {
            return Optional.empty();
        }
        ChestMenu chest = (ChestMenu) menu;
        int rows = chest.getRowCount();
        if ((rows != 3 && rows != 6)
                || chest.getType() != (rows == 3 ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6)
                || menu.slots.size() != rows * 9 + 36) {
            return Optional.empty();
        }
        // Reject overrides before the geometry reader invokes any slot callback.
        for (int index = 0; index < menu.slots.size(); index++) {
            Slot slot = menu.slots.get(index);
            if (slot.getClass() != Slot.class || slot.index != index) {
                return Optional.empty();
            }
        }
        Container container = chest.getContainer();
        List<Container> leaves = leaves(container, rows * 9, player);
        if (leaves.isEmpty() || !menu.stillValid(player)) {
            return Optional.empty();
        }
        List<Object> backings = new ArrayList<>();
        List<BlockEntity> entities = new ArrayList<>();
        IdentityHashMap<Object, Boolean> owners = new IdentityHashMap<>();
        owners.put(player.getInventory().getNonEquipmentItems(), true);
        for (Container leaf : leaves) {
            NonNullList<ItemStack> items = leaf instanceof SimpleContainer simple
                    ? simple.getItems() : ((ChestStockAccess) leaf).bento$items();
            if (items.getClass() != NonNullList.class || items.size() != leaf.getContainerSize()
                    || owners.put(items, true) != null) {
                return Optional.empty();
            }
            backings.add(items);
            if (leaf instanceof BlockEntity entity) {
                entities.add(entity);
            }
        }
        Optional<SortableArea> area = SortableArea.externalStorage(MenuSlots.read(menu, player), false);
        if (area.isEmpty() || area.get().grid().width() != 9
                || area.get().grid().height() != rows) {
            return Optional.empty();
        }
        List<Integer> ids = area.get().grid().menuIndices();
        if (ids.size() != rows * 9) {
            return Optional.empty();
        }
        List<Slot> storage = new ArrayList<>();
        IdentityHashMap<Container, BitSet> addresses = new IdentityHashMap<>();
        for (int cell = 0; cell < ids.size(); cell++) {
            int id = ids.get(cell);
            Slot slot = menu.slots.get(id);
            if (id != cell || slot.container != container || slot.getContainerSlot() != cell) {
                return Optional.empty();
            }
            Container leaf = leaves.get(0);
            int address = cell;
            if (leaves.size() == 2 && cell >= leaf.getContainerSize()) {
                address -= leaf.getContainerSize();
                leaf = leaves.get(1);
            }
            BitSet occupied = addresses.computeIfAbsent(leaf, ignored -> new BitSet());
            if (occupied.get(address) || leaf == player.getInventory()) {
                return Optional.empty();
            }
            occupied.set(address);
            storage.add(slot);
        }
        List<Slot> inventory = new ArrayList<>();
        BitSet inventoryCells = new BitSet();
        for (int id = storage.size(); id < menu.slots.size(); id++) {
            Slot slot = menu.slots.get(id);
            int cell = slot.getContainerSlot();
            if (slot.container != player.getInventory() || cell < 0 || cell >= 36
                    || Inventory.EQUIPMENT_SLOT_MAPPING.containsKey(cell)
                    || inventoryCells.get(cell)) {
                return Optional.empty();
            }
            inventoryCells.set(cell);
            inventory.add(slot);
        }
        if (inventoryCells.cardinality() != 36) {
            return Optional.empty();
        }
        return Optional.of(new WholeDepositView(menu, player, container,
                storage, inventory, ids, entities, backings));
    }

    private static List<Container> leaves(Container container, int size, Player player) {
        if (container.getClass() == SimpleContainer.class) {
            return container.getContainerSize() == size ? List.of(container) : List.of();
        }
        if (container.getClass() == ChestBlockEntity.class) {
            return size == 27 && usable((ChestBlockEntity) container, player)
                    ? List.of(container) : List.of();
        }
        if (container.getClass() != CompoundContainer.class || size != 54
                || !(container instanceof CompoundContainerAccess access)) {
            return List.of();
        }
        Container first = access.bento$first();
        Container second = access.bento$second();
        if (first == second || first.getClass() != ChestBlockEntity.class
                || second.getClass() != ChestBlockEntity.class
                || !usable((ChestBlockEntity) first, player)
                || !usable((ChestBlockEntity) second, player)) {
            return List.of();
        }
        return List.of(first, second);
    }

    private static boolean usable(ChestBlockEntity chest, Player player) {
        return chest instanceof BlockEntityChangeAccess && chest instanceof ChestStockAccess
                && chest.getContainerSize() == 27 && chest.getLootTable() == null
                && !chest.isRemoved() && chest.getLevel() == player.level()
                && chest.getLevel().getBlockEntity(chest.getBlockPos()) == chest
                && chest.canOpen(player) && chest.stillValid(player);
    }

    boolean sameStructure(WholeDepositView other) {
        return menu == other.menu && player == other.player && container == other.container
                && slots.equals(other.slots) && identical(storage, other.storage)
                && identical(inventory, other.inventory) && identical(entities, other.entities)
                && identical(backings, other.backings);
    }

    private static boolean identical(List<?> left, List<?> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (int index = 0; index < left.size(); index++) {
            if (left.get(index) != right.get(index)) {
                return false;
            }
        }
        return true;
    }

    List<BlockEntity> blockEntities() {
        return entities;
    }

    AbstractContainerMenu menu() {
        return menu;
    }

    List<Integer> slots() {
        return slots;
    }

    Slot storage(int cell) {
        return storage.get(cell);
    }

    Optional<Slot> source(int id) {
        if (id < storage.size() || id >= storage.size() + inventory.size()
                || menu.slots.size() != storage.size() + inventory.size()) {
            return Optional.empty();
        }
        Slot source = menu.slots.get(id);
        return source == inventory.get(id - storage.size()) && source.index == id
                ? Optional.of(source) : Optional.empty();
    }

    WholeDepositWire.Stock read(int sourceSlot) {
        Slot source = source(sourceSlot).orElseThrow(
                () -> new IllegalArgumentException("Source is not this menu's ordinary inventory"));
        List<ItemStack> cells = new ArrayList<>(storage.size());
        for (Slot slot : storage) {
            cells.add(slot.getItem().copy());
        }
        return new WholeDepositWire.Stock(cells, source.getItem().copy(), menu.getCarried().copy());
    }
}
