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
 * Which cells of a container hold something the game may let take a click over.
 *
 * <p>Before a swap the game asks the item in the cell whether it wants to handle the
 * click itself, and an item that says yes puts the other stack inside itself instead
 * of exchanging with it. A sort that clicked such a cell would not move the item; it
 * would empty whatever was carried into it. Those cells are frozen: the layout is cut
 * around them and no plan may click them.
 *
 * <p>The test is whether the item holds contents, not whether it is a bundle. In the
 * game as shipped only a bundle takes a click over — a shulker box behaves like any
 * other unstackable item — so covering bundles alone would be enough today. It is not
 * enough as a rule, because taking a click over is what a mod can add to any item that
 * already holds contents, and the shulker box is the obvious target for that. Reading
 * the component the item declares keeps the guard true for those mods without naming
 * either of them.
 *
 * <p>The test reads the component <em>table</em> rather than the patch, because an item
 * that declares contents keeps them at its default value, and asking for a non-default
 * component would call an empty bundle an ordinary item.
 *
 * <p>The charged-projectiles component is deliberately not counted. A loaded crossbow
 * carries it and a crossbow cannot hold arbitrary stacks, so freezing such a cell would
 * cost a player a cell without protecting anything.
 */
final class Bundles {

    /** The components that mean an item holds contents, and can be given a click to take. */
    private static final List<DataComponentType<?>> HOLDS_CONTENTS = List.of(
            DataComponents.BUNDLE_CONTENTS,
            DataComponents.CONTAINER);

    private Bundles() {
    }

    /** Whether this stack holds contents, and so may be given a click to take over. */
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
