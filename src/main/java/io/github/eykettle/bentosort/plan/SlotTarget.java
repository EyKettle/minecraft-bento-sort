package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.StackKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The contents a container should end up with, one entry per grid cell.
 *
 * <p>The snapshot is the whole answer the layout produces: it says nothing about
 * how to reach it, so the same snapshot serves a client that clicks slots, a
 * server that rewrites stacks, and a test that compares against an expectation.
 */
public final class SlotTarget {

    private final int width;
    private final int height;
    private final List<SlotState> cells;

    private SlotTarget(int width, int height, List<SlotState> cells) {
        this.width = width;
        this.height = height;
        this.cells = List.copyOf(cells);
    }

    /**
     * Reads a placement into per-cell contents.
     *
     * <p>Cells no region filled are empty. Cells a region filled but did not reach
     * — because the item ended partway through its last region — are empty too:
     * a region's remainder stays blank so the item's shape stays readable.
     */
    public static SlotTarget from(Placement placement) {
        int width = placement.layout().shape().width();
        int height = placement.layout().shape().height();
        List<SlotState> cells = new ArrayList<>(width * height);
        for (int index = 0; index < width * height; index++) {
            cells.add(SlotState.EMPTY);
        }
        for (RegionContent content : placement.contents()) {
            List<CellFill> fills = content.fills();
            List<Integer> indices = content.filledCellIndices();
            for (int i = 0; i < fills.size(); i++) {
                CellFill fill = fills.get(i);
                cells.set(indices.get(i), new SlotState(fill.item().stack(), fill.count()));
            }
        }
        return new SlotTarget(width, height, cells);
    }

    /**
     * Reads a placement into per-cell contents, keeping the cells a sort may not touch.
     *
     * <p>A frozen cell is in no region, so the layout says nothing about it. It is
     * read back as what it holds now, because that is what it must still hold when
     * the sort is done: a target that left one empty would ask the clicks to empty a
     * cell the guard exists to protect.
     *
     * @param placement what the layout wants
     * @param now       the container as it is, one entry per cell
     * @param frozen    the cells the sort may not touch
     */
    public static SlotTarget from(Placement placement, List<SlotState> now, FrozenCells frozen) {
        SlotTarget target = from(placement);
        if (frozen.isEmpty()) {
            return target;
        }
        List<SlotState> cells = new ArrayList<>(target.cells);
        for (int cell : frozen.indices()) {
            cells.set(cell, now.get(cell));
        }
        return new SlotTarget(target.width, target.height, cells);
    }

    /**
     * A target stated cell by cell, for callers that already know the contents
     * they want and need no layout to derive them.
     *
     * @param width how many cells make one row; the cell count must divide by it
     */
    public static SlotTarget of(int width, List<SlotState> cells) {
        if (width < 1) {
            throw new IllegalArgumentException("width must be at least 1, was " + width);
        }
        if (cells.isEmpty() || cells.size() % width != 0) {
            throw new IllegalArgumentException(
                    cells.size() + " cells do not divide into rows of " + width);
        }
        return new SlotTarget(width, cells.size() / width, cells);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** Contents of every cell in menu-slot order; empty entries are air. */
    public List<SlotState> cells() {
        return cells;
    }

    public SlotState at(int column, int row) {
        return cells.get(row * width + column);
    }

    public SlotState at(int index) {
        return cells.get(index);
    }

    public Optional<StackKey> itemAt(int index) {
        return Optional.ofNullable(cells.get(index).item());
    }

    /** Cells holding something, in menu-slot order. */
    public int occupiedCellCount() {
        return (int) cells.stream().filter(SlotState::isOccupied).count();
    }

    /** One cell's contents; an empty cell is air. */
    public record SlotState(StackKey item, int count) {

        public static final SlotState EMPTY = new SlotState(null, 0);

        public SlotState {
            if (item == null && count != 0) {
                throw new IllegalArgumentException("an empty cell cannot hold " + count);
            }
            if (item != null && count < 1) {
                throw new IllegalArgumentException(
                        "a cell holding " + item + " must hold at least one");
            }
        }

        public boolean isOccupied() {
            return item != null;
        }
    }
}
