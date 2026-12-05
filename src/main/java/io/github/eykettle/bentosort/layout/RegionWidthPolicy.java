package io.github.eykettle.bentosort.layout;

/**
 * How a container's width is cut into region columns.
 *
 * <p>The choice is a runtime setting, not a build-time one: the same build must be
 * able to serve a player who wants the extra cell in a full-size column and one who
 * wants evenly sized columns with nothing left over.
 */
public enum RegionWidthPolicy {

    /**
     * Full three-cell columns first; the leftover column keeps its own width. A
     * container nine cells wide gives 3/3/3, eight gives 3/3/2, and seven gives
     * 3/3/1 whose leftover cells stand alone as single-cell regions.
     */
    GREEDY,

    /**
     * Only two- and three-cell columns. A leftover of four cells becomes two
     * two-cell columns instead of a three and a one, so a container seven cells
     * wide gives 3/2/2 and never ends in a one-cell column. A container one cell
     * wide is the only shape that still yields a single-cell column.
     */
    EVEN
}
