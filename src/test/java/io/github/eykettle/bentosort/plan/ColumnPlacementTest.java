package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ColumnPlacementTest {

    @Test
    void roomAtTheNextColumnKeepsTheWholeGroupTogetherWithoutCompressing() {
        var planner = LayoutSettings.defaults().plannerFor(new ContainerShape(9, 3));
        var result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                planner.arrange(List.of(item("a", 4), item("b", 4), item("c", 1))));

        assertEquals(CompressionLevel.SEPARATE, result.level());
        assertEquals(List.of("a", "a", "-", "b", "b", "c", "-", "-", "-"),
                occupants(result.placement()));
        assertEquals(5, result.placement().regionsNeeded());
    }

    @Test
    void aFullChestDoesNotScatterAnotherGroupToRemoveAnUnavoidableSplit() {
        var result = Placement.place(RegionLayout.of(new ContainerShape(9, 3)),
                List.of(group("a", item("a", 4)), group("b", item("b", 4)),
                        group("c", item("c", 4)), group("d", item("d", 7))));

        assertTrue(result.fits());
        assertEquals(List.of("a", "a", "b", "b", "c", "c", "d", "d", "d"), occupants(result));
    }

    @Test
    void forAnUnavoidableGroupSplitThePlannerKeepsEachStackIdentityTogether() {
        ItemId map = ItemId.parse("filled_map");
        var first = new ItemStackSpec(new StackKey(map, "first"), 3, 1);
        var second = new ItemStackSpec(new StackKey(map, "second"), 6, 1);
        var placement = Placement.place(RegionLayout.of(new ContainerShape(9, 2)),
                List.of(group("maps", first, second)));

        assertTrue(placement.contents().get(0).isEmpty());
        assertEquals(List.of(0), columnsOf(placement, first));
        assertEquals(List.of(3), columnsOf(placement, second));
        assertEquals(6, placement.contents().stream().flatMap(region -> region.fills().stream())
                .filter(fill -> fill.item().equals(second)).mapToInt(CellFill::count).sum());
    }

    @Test
    void aNarrowColumnCannotBorrowAProtectedCell() {
        var shape = new ContainerShape(7, 2);
        var layout = RegionLayout.of(shape, RegionWidthPolicy.EVEN, Set.of(3, 4, 10));
        var placement = Placement.place(layout, List.of(group("a", item("a", 4)),
                group("b", item("b", 4))));

        assertTrue(placement.fits());
        assertEquals(List.of("a", "a", "-", "b", "b"), occupants(placement));
        assertEquals(List.of(5, 6, 12, 13), placement.contents().stream()
                .filter(region -> region.region().column() == 5)
                .flatMap(region -> region.filledCellIndices().stream()).toList());
    }

    @Test
    void aSingleRowStillPacksFromTheFirstCell() {
        var placement = Placement.place(RegionLayout.of(new ContainerShape(5, 1)),
                List.of(group("a", item("a", 2)), group("b", item("b", 1))));

        assertEquals(List.of("a", "a", "b", "-", "-"), occupants(placement));
    }

    private static List<Integer> columnsOf(Placement placement, ItemStackSpec item) {
        return placement.contents().stream()
                .filter(region -> region.fills().stream().anyMatch(fill -> fill.item().equals(item)))
                .map(region -> region.region().column()).distinct().toList();
    }

    private static List<String> occupants(Placement placement) {
        return placement.contents().stream().map(region -> region.isEmpty() ? "-"
                : region.fills().getFirst().item().item().path()).toList();
    }

    private static ItemStackSpec item(String name, int cells) {
        return ItemStackSpec.of(ItemId.parse(name), cells, 1);
    }

    private static StackGroup group(String name, ItemStackSpec... items) {
        return new StackGroup(name, FamilyId.of(name), List.of(items));
    }
}
