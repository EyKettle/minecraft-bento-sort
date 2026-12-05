package io.github.eykettle.bentosort.layout;

import java.util.List;

/**
 * One placement unit of the grid: a horizontal strip of cells inside a single
 * row, holding stacks of one item type and nothing of any other.
 *
 * @param ordinal     position in placement order, ascending
 * @param column      first grid column the strip covers
 * @param row         grid row the strip covers
 * @param cellIndices the strip's cells in fill order, left to right
 */
public record Region(int ordinal, int column, int row, List<Integer> cellIndices) {

    public Region {
        if (ordinal < 0) {
            throw new IllegalArgumentException("ordinal must not be negative, was " + ordinal);
        }
        if (cellIndices.isEmpty()) {
            throw new IllegalArgumentException("a region must cover at least one cell");
        }
        cellIndices = List.copyOf(cellIndices);
    }

    public int cellCount() {
        return cellIndices.size();
    }

    public int firstCellIndex() {
        return cellIndices.getFirst();
    }
}
