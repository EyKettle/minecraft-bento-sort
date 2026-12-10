package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.family.FamilyResolver;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SelectedCapacityTest {

    @Test
    void theNoticeUsesTheSelectedUsableLayoutNotItsPhysicalRegionCount() {
        var settings = new LayoutSettings(
                new FamilyResolverChain(List.of(FamilyResolver.byName())), FamilyOrder.empty(),
                item -> Set.of(), List.of(), RegionWidthPolicy.EVEN, CompactMode.AUTO,
                ItemGroups.NONE, false, DepositMode.OFF, true);
        var shape = new ContainerShape(7, 2);
        List<SlotTarget.SlotState> cells = new ArrayList<>(Collections.nCopies(14,
                SlotTarget.SlotState.EMPTY));
        for (int index = 0; index < 6; index++) {
            cells.set(index + 3, new SlotTarget.SlotState(StackKey.parse("probe:kind" + index), 1));
        }
        FrozenCells frozen = FrozenCells.at(List.of(0, 1, 2));
        var refusal = assertInstanceOf(SortDecision.DoesNotFit.class,
                SortDecision.wholeContainer(cells, shape, settings, item -> 64, frozen));

        assertEquals(6, settings.layoutOf(shape).regionCount());
        assertEquals(6, refusal.needed());
        assertEquals(5, refusal.available());
    }
}
