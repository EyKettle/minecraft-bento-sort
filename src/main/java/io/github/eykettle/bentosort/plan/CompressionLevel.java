package io.github.eykettle.bentosort.plan;

/**
 * How tightly items are packed into regions, in the order the planner tries them.
 *
 * <p>The level is a property of the whole container, never of one item: a layout
 * that folds some families while leaving others unfolded mixes two readings of
 * the same region and makes neither legible. The planner therefore steps every
 * group up together and stops at the first level where the container fits.
 */
public enum CompressionLevel {

    /**
     * Every item type holds its own region. A player finds an item by its family
     * and its form together, and no two forms share a region.
     */
    SEPARATE,

    /**
     * Items of one family share regions, so a family's forms sit together. This is
     * what makes a family read as one thing rather than several neighbours.
     */
    FAMILY,

    /**
     * Families that the game tags as one thing share regions. The grouping is
     * wider than a family, so an item's place depends on data the world supplies
     * rather than on its name.
     */
    TAG_GROUP;

    public CompressionLevel next() {
        return switch (this) {
            case SEPARATE -> FAMILY;
            case FAMILY -> TAG_GROUP;
            case TAG_GROUP -> TAG_GROUP;
        };
    }

    public boolean isLast() {
        return this == TAG_GROUP;
    }
}
