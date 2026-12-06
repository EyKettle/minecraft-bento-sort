package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.slots.SortableArea;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Which cells of a container hold something that eats what is put into it.
 *
 * <p>The game asks the item in a cell whether it wants to take a click over before it
 * performs a swap, and an item that says yes swallows the other stack instead of
 * exchanging with it. Sorting such a container by clicks therefore would not move the
 * item — it would delete whatever was carried into it. Those cells are frozen: the
 * layout is cut around them and no plan may click them.
 *
 * <p>Two component types answer yes: a bundle, and anything holding an item container
 * such as a shulker box. The test reads the component <em>table</em> rather than the
 * patch, because an empty bundle keeps its contents component at the item's default
 * value — asking for a non-default component would call an empty bundle an ordinary
 * item and let it eat the first stack that lands on it.
 *
 * <p>The charged-projectiles component is deliberately not counted. A loaded crossbow
 * carries it and no crossbow takes a click over, so counting it would freeze cells for
 * an item that cannot swallow anything.
 */
final class Bundles {

    /** The components whose presence means the item puts what it is given inside itself. */
    private static final List<DataComponentType<?>> HOLDS_CONTENTS = List.of(
            DataComponents.BUNDLE_CONTENTS,
            DataComponents.CONTAINER);

    private Bundles() {
    }

    /** Whether this stack puts what it is given inside itself instead of swapping. */
    static boolean holdsContents(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        for (DataComponentType<?> type : HOLDS_CONTENTS) {
            if (stack.getComponents().has(type)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The cells of an area whose contents a sort may not touch.
     *
     * @param area    the cells a sort may rearrange
     * @param menu    the menu those cells belong to
     * @param enabled whether the player asked for the guard at all
     */
    static FrozenCells cellsOf(SortableArea area, AbstractContainerMenu menu, boolean enabled) {
        if (!enabled) {
            return FrozenCells.none();
        }
        int cellCount = area.grid().shape().cellCount();
        List<Integer> frozen = new ArrayList<>();
        for (int cell = 0; cell < cellCount; cell++) {
            Slot slot = menu.slots.get(area.menuIndexOf(cell));
            if (holdsContents(slot.getItem())) {
                frozen.add(cell);
            }
        }
        return FrozenCells.at(frozen);
    }
}
