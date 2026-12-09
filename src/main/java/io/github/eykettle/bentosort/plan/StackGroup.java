package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.FamilyId;
import java.util.List;

/**
 * The stacks that must share one run of regions, in placement order.
 *
 * <p>The group is the unit a region is never shared with: two groups never sit in
 * the same region, while the stacks inside one group pack densely. What counts as
 * one group is the compression decision, established before this value is made.
 * Its label is diagnostic text, not the identity used to establish ownership.
 */
public record StackGroup(String label, FamilyId family, List<ItemStackSpec> items) {

    public StackGroup {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("group label must not be blank");
        }
        if (family == null) {
            throw new IllegalArgumentException("family must not be null");
        }
        if (items.isEmpty()) {
            throw new IllegalArgumentException("group " + label + " holds no items");
        }
        items = List.copyOf(items);
    }

    /** Total cells the group's stacks occupy when packed densely. */
    public int cellDemand() {
        int demand = 0;
        for (ItemStackSpec item : items) {
            demand += item.cellCount();
        }
        return demand;
    }

    public int itemTypeCount() {
        return items.size();
    }
}
