package io.github.eykettle.bentosort.slots;

import io.github.eykettle.bentosort.layout.ContainerShape;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * The grid a rectangle of menu slots forms, read off where the screen draws them.
 *
 * <p>Slots are grouped into columns by {@code x} and into rows by {@code y}, and
 * the grid is the rectangle those two sets span. When the supplied slots do not
 * fill it, {@link #of} returns empty; the caller declines rather than guessing a
 * shape the player never saw.
 *
 * <p>Only alignment is read. A screen that spaces its slots further apart than
 * sixteen pixels still produces the same grid.
 */
public final class SlotGrid {

    private final int width;
    private final int height;
    private final int[] menuIndexByCell;
    private final Map<Integer, Integer> cellByMenuIndex;

    private SlotGrid(int width, int height, int[] menuIndexByCell,
            Map<Integer, Integer> cellByMenuIndex) {
        this.width = width;
        this.height = height;
        this.menuIndexByCell = menuIndexByCell;
        this.cellByMenuIndex = Map.copyOf(cellByMenuIndex);
    }

    /**
     * Reads the grid a set of slots forms, or nothing when they do not form one.
     *
     * @param slots the slots to read; callers pass only the ones that may be
     *              rearranged, so the rectangle is the area the player can sort
     */
    public static Optional<SlotGrid> of(List<PlacedSlot> slots) {
        if (slots.isEmpty()) {
            return Optional.empty();
        }
        TreeSet<Integer> columns = new TreeSet<>();
        TreeSet<Integer> rows = new TreeSet<>();
        for (PlacedSlot slot : slots) {
            columns.add(slot.x());
            rows.add(slot.y());
        }
        int width = columns.size();
        int height = rows.size();
        if ((long) width * height != slots.size()) {
            return Optional.empty();
        }
        Map<Integer, Integer> columnIndex = indexByValue(columns);
        Map<Integer, Integer> rowIndex = indexByValue(rows);
        int[] menuIndexByCell = new int[width * height];
        Arrays.fill(menuIndexByCell, -1);
        Map<Integer, Integer> cellByMenuIndex = new HashMap<>();
        for (PlacedSlot slot : slots) {
            int cell = rowIndex.get(slot.y()) * width + columnIndex.get(slot.x());
            if (menuIndexByCell[cell] != -1
                    || cellByMenuIndex.putIfAbsent(slot.menuIndex(), cell) != null) {
                return Optional.empty();
            }
            menuIndexByCell[cell] = slot.menuIndex();
        }
        for (int menuIndex : menuIndexByCell) {
            if (menuIndex == -1) {
                return Optional.empty();
            }
        }
        return Optional.of(new SlotGrid(width, height, menuIndexByCell, cellByMenuIndex));
    }

    private static Map<Integer, Integer> indexByValue(TreeSet<Integer> ordered) {
        Map<Integer, Integer> index = new HashMap<>(ordered.size() * 2);
        int next = 0;
        for (int value : ordered) {
            index.put(value, next++);
        }
        return index;
    }

    public ContainerShape shape() {
        return new ContainerShape(width, height);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** The menu index of the slot at a cell, where cell 0 is the top-left. */
    public int menuIndexAt(int cell) {
        if (cell < 0 || cell >= menuIndexByCell.length) {
            throw new IndexOutOfBoundsException(
                    "cell " + cell + " outside 0.." + (menuIndexByCell.length - 1));
        }
        return menuIndexByCell[cell];
    }

    public int menuIndexAt(int column, int row) {
        return menuIndexAt(shape().indexOf(column, row));
    }

    /** The grid cell of a menu slot, or -1 when it is outside this grid. */
    public int cellIndexOf(int menuIndex) {
        return cellByMenuIndex.getOrDefault(menuIndex, -1);
    }

    /** Every menu index in grid order, top-left first, row by row. */
    public List<Integer> menuIndices() {
        List<Integer> indices = new ArrayList<>(menuIndexByCell.length);
        for (int menuIndex : menuIndexByCell) {
            indices.add(menuIndex);
        }
        return List.copyOf(indices);
    }
}
