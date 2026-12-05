package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.layout.Region;
import java.util.List;

/**
 * What one region holds, and which region that is.
 *
 * @param region the region being described
 * @param fills  per-cell contents in the region's fill order; empty when unused
 */
public record RegionContent(Region region, List<CellFill> fills) {

    public RegionContent {
        if (region == null) {
            throw new IllegalArgumentException("region must not be null");
        }
        if (fills.size() > region.cellCount()) {
            throw new IllegalArgumentException(
                    "region " + region.ordinal() + " holds " + region.cellCount()
                            + " cells, given " + fills.size() + " fills");
        }
        fills = List.copyOf(fills);
    }

    public boolean isEmpty() {
        return fills.isEmpty();
    }

    /** Grid indices of the cells this region fills, in fill order. */
    public List<Integer> filledCellIndices() {
        return region.cellIndices().subList(0, fills.size());
    }
}
