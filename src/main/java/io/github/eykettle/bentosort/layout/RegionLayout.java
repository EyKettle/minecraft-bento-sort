package io.github.eykettle.bentosort.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The regions of a container in placement order.
 *
 * <p>A region is a one-row strip at most {@value #PREFERRED_REGION_WIDTH} cells
 * wide, cut down to the container's width: full strips take the preferred width
 * and the last column keeps whatever is left over. Regions are ordered down each
 * column strip before moving to the next strip, so one column of the container
 * is filled completely before the next column starts.
 */
public final class RegionLayout {

    /** The width a region takes when the container width allows it. */
    public static final int PREFERRED_REGION_WIDTH = 3;

    private final ContainerShape shape;
    private final List<Region> regions;
    private final int columnCount;

    private RegionLayout(ContainerShape shape, List<Region> regions, int columnCount) {
        this.shape = shape;
        this.regions = regions;
        this.columnCount = columnCount;
    }

    public static RegionLayout of(ContainerShape shape) {
        if (shape.isSingleRow()) {
            return singleRow(shape);
        }
        int[] strips = splitIntoStrips(shape.width());
        List<Region> regions = new ArrayList<>();
        int ordinal = 0;
        int columnStart = 0;
        for (int stripWidth : strips) {
            for (int row = 0; row < shape.height(); row++) {
                List<Integer> cells = new ArrayList<>(stripWidth);
                for (int offset = 0; offset < stripWidth; offset++) {
                    cells.add(shape.indexOf(columnStart + offset, row));
                }
                regions.add(new Region(ordinal++, columnStart, row, cells));
            }
            columnStart += stripWidth;
        }
        return new RegionLayout(shape, List.copyOf(regions), strips.length);
    }

    /**
     * A container one row tall has no vertical structure to subdivide, so grid
     * regions are dropped and each cell stands as its own region: items pack
     * along the row without reserving neighbouring cells.
     */
    private static RegionLayout singleRow(ContainerShape shape) {
        List<Region> regions = new ArrayList<>(shape.width());
        for (int column = 0; column < shape.width(); column++) {
            regions.add(new Region(column, column, 0, List.of(shape.indexOf(column, 0))));
        }
        return new RegionLayout(shape, List.copyOf(regions), shape.width());
    }

    /**
     * Splits {@code width} into strip widths, widest first. The width fills with
     * preferred strips; the leftover column keeps its own width, so a container
     * one cell wider than a multiple of three ends in a one-cell column whose
     * cells stand alone rather than being rebalanced away.
     */
    static int[] splitIntoStrips(int width) {
        if (width < PREFERRED_REGION_WIDTH) {
            return new int[] {width};
        }
        int preferred = width / PREFERRED_REGION_WIDTH;
        int remainder = width % PREFERRED_REGION_WIDTH;
        if (remainder == 0) {
            return filled(preferred, PREFERRED_REGION_WIDTH);
        }
        int[] strips = new int[preferred + 1];
        java.util.Arrays.fill(strips, 0, preferred, PREFERRED_REGION_WIDTH);
        strips[preferred] = remainder;
        return strips;
    }

    private static int[] filled(int count, int value) {
        int[] strips = new int[count];
        java.util.Arrays.fill(strips, value);
        return strips;
    }

    public ContainerShape shape() {
        return shape;
    }

    /** Number of column strips the container is split into. */
    public int columnCount() {
        return columnCount;
    }

    public List<Region> regions() {
        return regions;
    }

    public int regionCount() {
        return regions.size();
    }

    public Region region(int ordinal) {
        return regions.get(ordinal);
    }
}
