package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.layout.Region;
import io.github.eykettle.bentosort.layout.RegionLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Where each region's contents go, and which groups did not fit.
 *
 * <p>Groups are placed one after another, each taking a run of whole regions. A
 * region never holds stacks of two groups, but it may hold several stacks of one
 * group: that is what folding means — a family's forms share a region instead of
 * reserving one each.
 */
public final class Placement {

    private final RegionLayout layout;
    private final List<RegionContent> contents;
    private final List<String> unplacedGroups;
    private final int regionsNeeded;

    private Placement(RegionLayout layout, List<RegionContent> contents,
            List<String> unplacedGroups, int regionsNeeded) {
        this.layout = layout;
        this.contents = List.copyOf(contents);
        this.unplacedGroups = List.copyOf(unplacedGroups);
        this.regionsNeeded = regionsNeeded;
    }

    /** Earliest-slot packing decides feasibility even when another placement leaves gaps. */
    static boolean fitsIn(RegionLayout layout, List<StackGroup> groups) {
        int region = 0;
        for (StackGroup group : groups) {
            int remaining = group.cellDemand();
            while (remaining > 0 && region < layout.regionCount()) {
                remaining -= layout.region(region++).cellCount();
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Places groups into the layout's regions in order.
     *
     * <p>Groups can leave space before their run to reduce splits across columns.
     * If no complete placement fits, the dense walk reports what would spill.
     */
    public static Placement place(RegionLayout layout, List<StackGroup> groups) {
        List<RegionContent> contents = new ArrayList<>(layout.regionCount());
        for (Region region : layout.regions()) {
            contents.add(new RegionContent(region, List.of()));
        }

        List<String> unplaced = new ArrayList<>();
        List<List<CellFill>> fills = groups.stream().map(Placement::flatten).toList();
        int[] starts = ColumnPlacement.starts(layout, fills).orElse(null);
        int cursor = 0;
        int needed = 0;
        for (int index = 0; index < groups.size(); index++) {
            if (starts != null) {
                cursor = starts[index];
            }
            List<CellFill> pending = fills.get(index);
            int next = 0;
            boolean spilled = false;
            while (next < pending.size()) {
                int regionCells = cursor < layout.regionCount()
                        ? layout.region(cursor).cellCount()
                        : lastRegionCells(layout);
                int take = Math.min(regionCells, pending.size() - next);
                if (cursor < layout.regionCount()) {
                    contents.set(cursor, new RegionContent(
                            layout.region(cursor), List.copyOf(pending.subList(next, next + take))));
                } else {
                    spilled = true;
                }
                next += take;
                cursor++;
                needed++;
            }
            if (spilled) {
                unplaced.add(groups.get(index).key());
            }
        }
        return new Placement(layout, contents, unplaced, needed);
    }

    /**
     * The width a region past the end of the layout would have had, so a report of
     * how many regions the contents want still counts in the container's own unit.
     */
    private static int lastRegionCells(RegionLayout layout) {
        return layout.regionCount() == 0 ? 1 : layout.region(layout.regionCount() - 1).cellCount();
    }

    private static List<CellFill> flatten(StackGroup group) {
        List<CellFill> cells = new ArrayList<>(group.cellDemand());
        for (ItemStackSpec item : group.items()) {
            int stacks = item.cellCount();
            for (int index = 0; index < stacks; index++) {
                cells.add(new CellFill(item, item.stackSizeAt(index)));
            }
        }
        return cells;
    }

    public RegionLayout layout() {
        return layout;
    }

    /** Content of every region in placement order, including empty ones. */
    public List<RegionContent> contents() {
        return contents;
    }

    /** True when every group found regions to occupy. */
    public boolean fits() {
        return unplacedGroups.isEmpty();
    }

    /** Keys of the groups that found no room, in the order they were skipped. */
    public List<String> unplacedGroups() {
        return unplacedGroups;
    }

    /** Number of regions actually holding something. */
    public int occupiedRegionCount() {
        return (int) contents.stream().filter(content -> !content.isEmpty()).count();
    }

    /**
     * How many regions the contents ask for, whether or not the container has them.
     *
     * <p>This is the number a player needs to see when the container is too small:
     * it is counted in whole regions at the level this placement was made, so it
     * says how much more room the contents want rather than how many cells are in
     * the wrong place.
     */
    public int regionsNeeded() {
        return regionsNeeded;
    }
}
