package io.github.eykettle.bentosort.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A cell the player points at has to lead back to the strip that holds it, or a
 * sort aimed at one region would have no way to say which region that is.
 */
class RegionLookupTest {

    @Test
    @DisplayName("every cell answers with the region it is drawn in")
    void everyCellFindsItsOwnRegion() {
        for (int width = 1; width <= 12; width++) {
            for (int height = 1; height <= 5; height++) {
                ContainerShape shape = new ContainerShape(width, height);
                for (RegionWidthPolicy policy : RegionWidthPolicy.values()) {
                    RegionLayout layout = RegionLayout.of(shape, policy);
                    for (Region region : layout.regions()) {
                        for (int cell : region.cellIndices()) {
                            assertEquals(region, layout.regionContaining(cell).orElseThrow(),
                                    shape + " " + policy + " cell " + cell);
                        }
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("a cell outside the container names no region")
    void aCellOutsideTheContainerFindsNothing() {
        RegionLayout layout = RegionLayout.of(new ContainerShape(9, 3));

        assertTrue(layout.regionContaining(-1).isEmpty());
        assertTrue(layout.regionContaining(27).isEmpty());
    }

    @Test
    @DisplayName("the lookup agrees with the strip the layout drew, not with a recount")
    void theLookupReadsTheLayoutsOwnRegions() {
        RegionLayout layout = RegionLayout.of(new ContainerShape(7, 2), RegionWidthPolicy.EVEN);

        // Width 7 under the even policy is 3 + 2 + 2, so cells 0..2 and 7..9 are
        // in three-wide strips and 4..6 and 11..13 are not.
        assertEquals(3, layout.regionContaining(0).orElseThrow().cellCount());
        assertEquals(2, layout.regionContaining(4).orElseThrow().cellCount());
        assertEquals(2, layout.regionContaining(11).orElseThrow().cellCount());
    }
}
