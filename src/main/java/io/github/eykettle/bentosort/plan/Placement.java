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

    private Placement(RegionLayout layout, List<RegionContent> contents,
            List<String> unplacedGroups) {
        this.layout = layout;
        this.contents = List.copyOf(contents);
        this.unplacedGroups = List.copyOf(unplacedGroups);
    }

    /**
     * Places groups into the layout's regions in order.
     *
     * <p>Placement never fails: a group that runs past the last region is recorded
     * as unplaced and the remaining groups follow it into the same record. A caller
     * that must place everything reads {@link #fits()} and compresses until it does.
     */
    public static Placement place(RegionLayout layout, List<StackGroup> groups) {
        List<RegionContent> contents = new ArrayList<>(layout.regionCount());
        for (Region region : layout.regions()) {
            contents.add(new RegionContent(region, List.of()));
        }

        List<String> unplaced = new ArrayList<>();
        int cursor = 0;
        for (StackGroup group : groups) {
            if (cursor >= layout.regionCount()) {
                unplaced.add(group.key());
                continue;
            }
            List<CellFill> pending = flatten(group);
            int next = 0;
            while (next < pending.size() && cursor < layout.regionCount()) {
                Region region = layout.region(cursor);
                int take = Math.min(region.cellCount(), pending.size() - next);
                List<CellFill> slice = List.copyOf(pending.subList(next, next + take));
                contents.set(cursor, new RegionContent(region, slice));
                next += take;
                cursor++;
            }
            if (next < pending.size()) {
                unplaced.add(group.key());
            }
        }
        return new Placement(layout, contents, unplaced);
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
}
