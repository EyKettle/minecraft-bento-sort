package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.Region;
import io.github.eykettle.bentosort.layout.RegionLayout;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Chooses ordered group starts that minimize splits across the layout's columns. */
final class ColumnPlacement {

    private ColumnPlacement() {
    }

    static Optional<int[]> starts(RegionLayout layout, List<List<CellFill>> groups) {
        if (layout.shape().isSingleRow() || layout.columnCount() < 2 || groups.isEmpty()) {
            return Optional.empty();
        }
        int regions = layout.regionCount();
        if (groups.size() > regions) {
            return Optional.empty();
        }
        int[][] ends = new int[groups.size()][regions];
        Score[] next = new Score[regions + 1];
        Score[] current = new Score[regions + 1];
        Arrays.fill(next, new Score(0, 0, 0));
        for (int group = groups.size() - 1; group >= 0; group--) {
            current[regions] = null;
            for (int start = regions - 1; start >= 0; start--) {
                Score skipped = current[start + 1] == null ? null
                        : current[start + 1].skip(layout.region(start).cellCount());
                Span span = spanAt(layout, groups.get(group), start);
                Score placed = span == null || next[span.end()] == null ? null
                        : next[span.end()].place(span);
                // A tie favors placing this group at the earlier start.
                boolean place = placed != null && (skipped == null || placed.compareTo(skipped) <= 0);
                ends[group][start] = place ? span.end() : -1;
                current[start] = place ? placed : skipped;
            }
            Score[] swap = next;
            next = current;
            current = swap;
        }
        if (next[0] == null) {
            return Optional.empty();
        }
        int[] starts = new int[groups.size()];
        int cursor = 0;
        for (int group = 0; group < groups.size(); group++) {
            while (ends[group][cursor] < 0) {
                cursor++;
            }
            starts[group] = cursor;
            cursor = ends[group][cursor];
        }
        return Optional.of(starts);
    }

    private static Span spanAt(RegionLayout layout, List<CellFill> fills, int start) {
        Map<StackKey, Integer> previousColumns = new HashMap<>();
        int column = layout.region(start).column();
        int offset = 0;
        int groupCrossings = 0;
        int stackCrossings = 0;
        for (int i = start; i < layout.regionCount(); i++) {
            Region region = layout.region(i);
            if (column != region.column()) {
                groupCrossings++;
                column = region.column();
            }
            int cells = Math.min(region.cellCount(), fills.size() - offset);
            for (int cell = 0; cell < cells; cell++) {
                var stack = fills.get(offset++).item().stack();
                Integer previous = previousColumns.put(stack, column);
                if (previous != null && previous != column) {
                    stackCrossings++;
                }
            }
            if (offset == fills.size()) {
                return new Span(i + 1, groupCrossings, stackCrossings);
            }
        }
        return null;
    }

    private record Span(int end, int groupCrossings, int stackCrossings) {
    }

    private record Score(int groupCrossings, int stackCrossings, int skippedCells)
            implements Comparable<Score> {

        Score skip(int cells) {
            return new Score(groupCrossings, stackCrossings, skippedCells + cells);
        }

        Score place(Span span) {
            return new Score(groupCrossings + span.groupCrossings(),
                    stackCrossings + span.stackCrossings(), skippedCells);
        }

        @Override
        public int compareTo(Score other) {
            int groups = Integer.compare(groupCrossings, other.groupCrossings);
            if (groups != 0) {
                return groups;
            }
            int stacks = Integer.compare(stackCrossings, other.stackCrossings);
            return stacks != 0 ? stacks : Integer.compare(skippedCells, other.skippedCells);
        }
    }
}
