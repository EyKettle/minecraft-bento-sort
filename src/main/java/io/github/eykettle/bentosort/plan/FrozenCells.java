package io.github.eykettle.bentosort.plan;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

/**
 * The cells of a container a sort may not touch.
 *
 * <p>A cell is frozen when it holds an item that takes the click over and puts what
 * it is given inside itself: a bundle, a shulker box. The game asks such an item
 * before it performs a swap, and the item answers by swallowing the other stack, so
 * a layout that moved one of them would not move it — it would delete what was
 * being carried into it. Those cells are therefore taken out of the layout
 * altogether: they are not available for anything to be placed in, and nothing is
 * read out of them.
 *
 * <p>A sort with nothing frozen behaves exactly as one written before this existed,
 * which is what makes the guard something a player can turn off.
 */
public final class FrozenCells {

    private static final FrozenCells NONE = new FrozenCells(Set.of());

    private final Set<Integer> indices;

    private FrozenCells(Set<Integer> indices) {
        this.indices = indices;
    }

    /** No cell is frozen. */
    public static FrozenCells none() {
        return NONE;
    }

    /** The given cells are frozen; the order they are named in does not matter. */
    public static FrozenCells at(Collection<Integer> cells) {
        if (cells.isEmpty()) {
            return NONE;
        }
        return new FrozenCells(Set.copyOf(new TreeSet<>(cells)));
    }

    public boolean isEmpty() {
        return indices.isEmpty();
    }

    public int count() {
        return indices.size();
    }

    public boolean contains(int cell) {
        return indices.contains(cell);
    }

    /** The frozen cells, ascending. */
    public Set<Integer> indices() {
        return indices;
    }
}
