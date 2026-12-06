package io.github.eykettle.bentosort.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The regions of a container in placement order.
 *
 * <p>A region is a one-row strip, at most {@value #PREFERRED_REGION_WIDTH} cells
 * wide, cut down to the container's width. Regions are ordered down each column
 * strip before moving to the next strip, so one column of the container is
 * filled completely before the next column starts.
 *
 * <p>How the width is cut follows {@link RegionWidthPolicy}, which the player
 * chooses at runtime.
 */
public final class RegionLayout {

    /** The width a region takes when the container width allows it. */
    public static final int PREFERRED_REGION_WIDTH = 3;

    private final ContainerShape shape;
    private final RegionWidthPolicy policy;
    private final List<Region> regions;
    private final int columnCount;

    private RegionLayout(ContainerShape shape, RegionWidthPolicy policy, List<Region> regions,
            int columnCount) {
        this.shape = shape;
        this.policy = policy;
        this.regions = regions;
        this.columnCount = columnCount;
    }

    /** A layout cut the way the default policy cuts it. */
    public static RegionLayout of(ContainerShape shape) {
        return of(shape, RegionWidthPolicy.GREEDY);
    }

    public static RegionLayout of(ContainerShape shape, RegionWidthPolicy policy) {
        return of(shape, policy, Set.of());
    }

    /**
     * The layout of a container, with some of its cells left out.
     *
     * <p>An omitted cell belongs to no region. Nothing is laid out into it and
     * nothing is read out of it, which is what a cell a sort may not touch needs:
     * a strip that still listed it would be a strip whose contents could be moved
     * by the very layout that was meant to leave them alone.
     *
     * <p>A strip whose cells are all omitted is dropped rather than kept empty, and
     * the remaining strips are numbered again from zero, so placement order stays a
     * run of whole regions with no gap in it.
     */
    public static RegionLayout of(ContainerShape shape, RegionWidthPolicy policy,
            Set<Integer> omitted) {
        if (shape.isSingleRow()) {
            return singleRow(shape, policy, omitted);
        }
        int[] strips = splitIntoStrips(shape.width(), policy);
        List<Region> regions = new ArrayList<>();
        int columnStart = 0;
        for (int stripWidth : strips) {
            for (int row = 0; row < shape.height(); row++) {
                List<Integer> cells = new ArrayList<>(stripWidth);
                for (int offset = 0; offset < stripWidth; offset++) {
                    int cell = shape.indexOf(columnStart + offset, row);
                    if (!omitted.contains(cell)) {
                        cells.add(cell);
                    }
                }
                if (!cells.isEmpty()) {
                    regions.add(new Region(regions.size(), columnStart, row, cells));
                }
            }
            columnStart += stripWidth;
        }
        return new RegionLayout(shape, policy, List.copyOf(regions), strips.length);
    }

    /**
     * A container one row tall has no vertical structure to subdivide, so grid
     * regions are dropped and each cell stands as its own region: items pack
     * along the row without reserving neighbouring cells.
     */
    private static RegionLayout singleRow(ContainerShape shape, RegionWidthPolicy policy,
            Set<Integer> omitted) {
        List<Region> regions = new ArrayList<>(shape.width());
        for (int column = 0; column < shape.width(); column++) {
            int cell = shape.indexOf(column, 0);
            if (!omitted.contains(cell)) {
                regions.add(new Region(regions.size(), column, 0, List.of(cell)));
            }
        }
        return new RegionLayout(shape, policy, List.copyOf(regions), shape.width());
    }

    static int[] splitIntoStrips(int width, RegionWidthPolicy policy) {
        return switch (policy) {
            case GREEDY -> greedyStrips(width);
            case EVEN -> evenStrips(width);
        };
    }

    /**
     * Fills the width with full strips and gives the leftover its own column, so a
     * container one cell wider than a multiple of three ends in a one-cell column.
     */
    private static int[] greedyStrips(int width) {
        if (width < PREFERRED_REGION_WIDTH) {
            return new int[] {width};
        }
        int full = width / PREFERRED_REGION_WIDTH;
        int remainder = width % PREFERRED_REGION_WIDTH;
        if (remainder == 0) {
            return filled(full, PREFERRED_REGION_WIDTH);
        }
        int[] strips = new int[full + 1];
        Arrays.fill(strips, 0, full, PREFERRED_REGION_WIDTH);
        strips[full] = remainder;
        return strips;
    }

    /**
     * Keeps every column at two or three cells, so no column is left as a lone
     * strand of single cells. A leftover of one cell pulls a three-cell column
     * apart into two two-cell ones; a width below three is still one two-cell
     * column plus, for an odd width, a single cell that has nowhere else to go.
     */
    private static int[] evenStrips(int width) {
        if (width < PREFERRED_REGION_WIDTH) {
            return new int[] {width};
        }
        int full = width / PREFERRED_REGION_WIDTH;
        int remainder = width % PREFERRED_REGION_WIDTH;
        return switch (remainder) {
            case 0 -> filled(full, PREFERRED_REGION_WIDTH);
            case 2 -> {
                int[] strips = new int[full + 1];
                Arrays.fill(strips, 0, full, PREFERRED_REGION_WIDTH);
                strips[full] = 2;
                yield strips;
            }
            default -> {
                // One cell over a multiple of three: trade a three for two twos.
                int[] strips = new int[full + 1];
                Arrays.fill(strips, 0, full - 1, PREFERRED_REGION_WIDTH);
                strips[full - 1] = 2;
                strips[full] = 2;
                yield strips;
            }
        };
    }

    private static int[] filled(int count, int value) {
        int[] strips = new int[count];
        Arrays.fill(strips, value);
        return strips;
    }

    public ContainerShape shape() {
        return shape;
    }

    public RegionWidthPolicy policy() {
        return policy;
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

    /**
     * The region a grid cell belongs to.
     *
     * <p>Every cell belongs to exactly one region, and the answer follows the same
     * cut the layout was made with, so a caller that starts from a cell the player
     * pointed at lands on the strip that cell is drawn in.
     */
    public Optional<Region> regionContaining(int cellIndex) {
        for (Region region : regions) {
            if (region.cellIndices().contains(cellIndex)) {
                return Optional.of(region);
            }
        }
        return Optional.empty();
    }
}
