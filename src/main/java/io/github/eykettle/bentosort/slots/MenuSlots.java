package io.github.eykettle.bentosort.slots;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Describes slot ownership for both the screen and the server that owns its menu. */
public final class MenuSlots {

    private MenuSlots() {
    }

    public static OpenedMenu read(AbstractContainerMenu menu, Player player) {
        Inventory inventory = player.getInventory();
        Map<Container, Integer> owners = new IdentityHashMap<>();
        List<OwnedSlot> slots = new ArrayList<>(menu.slots.size());
        for (Slot slot : menu.slots) {
            int owner = owners.computeIfAbsent(slot.container, ignored -> owners.size());
            slots.add(new OwnedSlot(slot.index, slot.x, slot.y, owner,
                    slot.getContainerSlot(), slot.mayPlace(ItemStack.EMPTY)));
        }
        return new OpenedMenu(kindOf(menu, player), slots, owners.getOrDefault(inventory, -1));
    }

    private static MenuKind kindOf(AbstractContainerMenu menu, Player player) {
        if (menu == player.inventoryMenu) {
            return MenuKind.OWN_INVENTORY;
        }
        try {
            Identifier id = BuiltInRegistries.MENU.getKey(menu.getType());
            return MenuTypes.kindOf(id == null ? "" : id.toString());
        } catch (UnsupportedOperationException noMenuType) {
            return MenuKind.UNKNOWN;
        }
    }
}
