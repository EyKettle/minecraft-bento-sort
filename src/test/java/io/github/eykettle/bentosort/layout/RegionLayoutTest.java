package io.github.eykettle.bentosort.layout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RegionLayoutTest {

    @Test
    void standardChestSplitsIntoThreeColumnsOfThreeRegions() {
        RegionLayout layout = RegionLayout.of(new ContainerShape(9, 3));

        assertEquals(3, layout.columnCount());
        assertEquals(9, layout.regionCount());
        for (Region region : layout.regions()) {
            assertEquals(3, region.cellCount());
        }
    }

    @Test
    void regionsRunDownAColumnBeforeStartingTheNext() {
        RegionLayout layout = RegionLayout.of(new ContainerShape(9, 3));

        List<Integer> firstCells = layout.regions().stream()
                .map(Region::firstCellIndex)
                .toList();
        assertEquals(List.of(0, 9, 18, 3, 12, 21, 6, 15, 24), firstCells);
    }

    @Test
    void aBandOfThreeRegionsCoversASquare() {
        RegionLayout layout = RegionLayout.of(new ContainerShape(9, 3));

        Set<Integer> band = new HashSet<>();
        for (int ordinal = 0; ordinal < 3; ordinal++) {
            band.addAll(layout.region(ordinal).cellIndices());
        }
        assertEquals(Set.of(0, 1, 2, 9, 10, 11, 18, 19, 20), band);
    }

    @Test
    void everyCellBelongsToExactlyOneRegion() {
        for (int width = 1; width <= 12; width++) {
            for (int height = 2; height <= 6; height++) {
                ContainerShape shape = new ContainerShape(width, height);
                List<Integer> covered = new ArrayList<>();
                for (Region region : RegionLayout.of(shape).regions()) {
                    covered.addAll(region.cellIndices());
                }
                assertEquals(shape.cellCount(), covered.size(), shape.toString());
                assertEquals(shape.cellCount(), new HashSet<>(covered).size(), shape.toString());
            }
        }
    }

    @Test
    void fullColumnsAreThreeWideAndTheRemainderKeepsItsOwnWidth() {
        assertArrayEquals(new int[] {3, 3, 3}, RegionLayout.splitIntoStrips(9));
        assertArrayEquals(new int[] {3, 3, 2}, RegionLayout.splitIntoStrips(8));
        assertArrayEquals(new int[] {3, 3, 1}, RegionLayout.splitIntoStrips(7));
        assertArrayEquals(new int[] {3, 2}, RegionLayout.splitIntoStrips(5));
        assertArrayEquals(new int[] {3, 1}, RegionLayout.splitIntoStrips(4));
        assertArrayEquals(new int[] {2}, RegionLayout.splitIntoStrips(2));
        assertArrayEquals(new int[] {1}, RegionLayout.splitIntoStrips(1));
    }

    @Test
    void fullColumnsNeverDifferFromThree() {
        for (int width = 4; width <= 24; width++) {
            int[] strips = RegionLayout.splitIntoStrips(width);
            int narrow = 0;
            for (int strip : strips) {
                assertTrue(strip <= RegionLayout.PREFERRED_REGION_WIDTH, "width " + width);
                if (strip < RegionLayout.PREFERRED_REGION_WIDTH) {
                    narrow++;
                }
            }
            assertTrue(narrow <= 1, "width " + width + " narrowed " + narrow + " strips");
            if (width % RegionLayout.PREFERRED_REGION_WIDTH != 0) {
                assertEquals(width % RegionLayout.PREFERRED_REGION_WIDTH, strips[strips.length - 1],
                        "width " + width);
            }
        }
    }

    @Test
    void aLeftoverColumnOfOneCellLeavesEachCellStandingAlone() {
        RegionLayout layout = RegionLayout.of(new ContainerShape(7, 2));

        List<Region> singletons = layout.regions().stream()
                .filter(region -> region.cellCount() == 1)
                .toList();
        assertEquals(2, singletons.size());
        assertEquals(List.of(6, 13), singletons.stream().map(Region::firstCellIndex).toList());
    }

    @Test
    void aLeftoverColumnOfTwoCellsFormsOneRegionPerRow() {
        RegionLayout layout = RegionLayout.of(new ContainerShape(8, 2));

        List<Region> leftover = layout.regions().stream()
                .filter(region -> region.column() == 6)
                .toList();
        assertEquals(2, leftover.size());
        for (Region region : leftover) {
            assertEquals(2, region.cellCount());
        }
    }

    @Test
    void singleRowContainersDropGridRegions() {
        RegionLayout layout = RegionLayout.of(new ContainerShape(9, 1));

        assertEquals(9, layout.regionCount());
        for (Region region : layout.regions()) {
            assertEquals(1, region.cellCount());
        }
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8),
                layout.regions().stream().map(Region::firstCellIndex).toList());
    }

    @Test
    void regionOrdinalsFollowPlacementOrder() {
        RegionLayout layout = RegionLayout.of(new ContainerShape(9, 3));

        for (int ordinal = 0; ordinal < layout.regionCount(); ordinal++) {
            assertEquals(ordinal, layout.region(ordinal).ordinal());
        }
    }

    @Test
    void shapeRejectsDegenerateSizes() {
        assertThrows(IllegalArgumentException.class, () -> new ContainerShape(0, 3));
        assertThrows(IllegalArgumentException.class, () -> new ContainerShape(3, 0));
    }
}
