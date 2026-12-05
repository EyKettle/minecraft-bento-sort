package io.github.eykettle.bentosort.slots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.layout.ContainerShape;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SlotGridTest {

    /** Slots laid out the way a chest screen draws its top-left slot at (8, 18). */
    private static List<PlacedSlot> rectangle(int columns, int rows, int startMenuIndex,
            int firstX, int firstY, int step) {
        List<PlacedSlot> slots = new ArrayList<>(columns * rows);
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                slots.add(new PlacedSlot(startMenuIndex + row * columns + column,
                        firstX + column * step, firstY + row * step));
            }
        }
        return slots;
    }

    @Test
    @DisplayName("a chest's nine by three slots read as a nine by three grid")
    void chestSlotsReadAsTheirGrid() {
        Optional<SlotGrid> grid = SlotGrid.of(rectangle(9, 3, 0, 8, 18, 18));

        assertTrue(grid.isPresent());
        assertEquals(new ContainerShape(9, 3), grid.get().shape());
        assertEquals(0, grid.get().menuIndexAt(0, 0));
        assertEquals(8, grid.get().menuIndexAt(8, 0));
        assertEquals(26, grid.get().menuIndexAt(8, 2));
    }

    @Test
    @DisplayName("cell order runs along each row, because the menu addresses slots that way")
    void cellOrderIsRowMajor() {
        // Two columns, two rows: menu index 0 1 / 2 3.
        SlotGrid grid = SlotGrid.of(rectangle(2, 2, 0, 8, 18, 18)).orElseThrow();

        assertEquals(List.of(0, 1, 2, 3), grid.menuIndices());
        assertEquals(2, grid.menuIndexAt(0, 1));
    }

    @Test
    @DisplayName("slots placed at a wider pitch still read as the same grid")
    void spacingDoesNotChangeTheGrid() {
        SlotGrid tight = SlotGrid.of(rectangle(9, 3, 0, 8, 18, 18)).orElseThrow();
        SlotGrid wide = SlotGrid.of(rectangle(9, 3, 0, 40, 90, 25)).orElseThrow();

        assertEquals(tight.shape(), wide.shape());
        assertEquals(tight.menuIndices(), wide.menuIndices());
    }

    @Test
    @DisplayName("slots that leave a hole in their rectangle form no grid")
    void aHoleInTheRectangleRejectsTheGrid() {
        // A furnace: input on top, fuel below, output off to the right. Eight
        // slots span a two by two rectangle but do not fill a three by three one.
        List<PlacedSlot> furnace = List.of(
                new PlacedSlot(0, 56, 17),
                new PlacedSlot(1, 56, 53),
                new PlacedSlot(2, 116, 31));

        assertFalse(SlotGrid.of(furnace).isPresent());
    }

    @Test
    @DisplayName("two slots drawn on one pixel form no grid")
    void overlappingSlotsRejectTheGrid() {
        List<PlacedSlot> overlapping = List.of(
                new PlacedSlot(0, 8, 18),
                new PlacedSlot(1, 8, 18));

        assertFalse(SlotGrid.of(overlapping).isPresent());
    }

    @Test
    @DisplayName("no slots form no grid")
    void anEmptyMenuHasNoGrid() {
        assertFalse(SlotGrid.of(List.of()).isPresent());
    }

    @Test
    @DisplayName("a single slot is a one by one grid")
    void oneSlotIsAOneByOneGrid() {
        SlotGrid grid = SlotGrid.of(List.of(new PlacedSlot(5, 80, 31))).orElseThrow();

        assertEquals(new ContainerShape(1, 1), grid.shape());
        assertEquals(5, grid.menuIndexAt(0));
    }

    @Test
    @DisplayName("menu order need not match grid order, and the grid keeps the menu's indices")
    void menuOrderAndGridOrderDiffer() {
        // The player's inventory bottom-left slot is drawn last but sits at the
        // grid's bottom-left cell; the menu numbers slots in its own order.
        List<PlacedSlot> shuffled = List.of(
                new PlacedSlot(3, 8, 18),
                new PlacedSlot(1, 26, 36),
                new PlacedSlot(2, 8, 36),
                new PlacedSlot(0, 26, 18));

        SlotGrid grid = SlotGrid.of(shuffled).orElseThrow();

        assertEquals(3, grid.menuIndexAt(0, 0));
        assertEquals(0, grid.menuIndexAt(1, 0));
        assertEquals(2, grid.menuIndexAt(0, 1));
        assertEquals(1, grid.menuIndexAt(1, 1));
    }

    @Test
    @DisplayName("reading a cell outside the grid fails loudly")
    void outOfRangeCellFails() {
        SlotGrid grid = SlotGrid.of(rectangle(2, 2, 0, 8, 18, 18)).orElseThrow();

        assertThrows(IndexOutOfBoundsException.class, () -> grid.menuIndexAt(4));
        assertThrows(IndexOutOfBoundsException.class, () -> grid.menuIndexAt(2, 0));
    }
}
