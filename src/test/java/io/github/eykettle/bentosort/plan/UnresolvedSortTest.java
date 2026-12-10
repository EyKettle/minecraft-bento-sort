package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UnresolvedSortTest {

    private static LayoutSettings limitedSettings() {
        var parsed = LayoutConfig.parse("""
                {"resolvers":["table"],"families":[
                    {"id":"iron","members":["iron_ingot"]}]}
                """);
        assertTrue(parsed.isClean(), parsed.problems().toString());
        return parsed.config().toSettings(item -> Set.of(), ItemGroups.NONE);
    }

    private static SortableArea area() {
        List<OwnedSlot> slots = new ArrayList<>();
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 3; column++) {
                int index = row * 3 + column;
                slots.add(new OwnedSlot(index, 8 + column * 18, 18 + row * 18,
                        1, index, true));
            }
        }
        return SortableArea.of(slots,
                SortableArea.containerMeant(slots, -1, -1, false), -1).orElseThrow();
    }

    private static List<SlotTarget.SlotState> cells() {
        List<SlotTarget.SlotState> cells = new ArrayList<>(Collections.nCopies(6,
                SlotTarget.SlotState.EMPTY));
        cells.set(0, new SlotTarget.SlotState(StackKey.parse("coal"), 1));
        cells.set(1, new SlotTarget.SlotState(StackKey.parse("iron_ingot"), 1));
        return cells;
    }

    private static SortMessages.Message refuse(SortRequest request,
            List<SlotTarget.SlotState> cells) {
        return assertInstanceOf(SortRun.Start.Stopped.class,
                SortRun.press(request, cells, limitedSettings(), item -> 64,
                        7, false, ClickPace.INSTANT, FrozenCells.none())).message();
    }

    @Test
    void bothManualScopesExplainTheUnmatchedItemWithoutStartingClicks() {
        for (boolean whole : List.of(true, false)) {
            SortRequest request = SortRequest.press(area(), 0, whole);
            List<SlotTarget.SlotState> cells = cells();
            List<SlotTarget.SlotState> before = List.copyOf(cells);
            SortMessages.Message message = refuse(request, cells);

            assertTrue(request.announce());
            assertEquals("bento-sort.notice.unresolved-family", message.key());
            assertArrayEquals(new Object[]{"minecraft:coal"}, message.arguments());
            assertEquals(before, cells);
        }
    }

    @Test
    void automaticRequestsRefuseWithoutChangingTheirSilentPolicy() {
        SortableArea area = area();
        for (SortRequest request : List.of(SortRequest.onOpen(area),
                SortRequest.afterTransfer(area))) {
            List<SlotTarget.SlotState> cells = cells();
            List<SlotTarget.SlotState> before = List.copyOf(cells);
            assertFalse(request.announce());
            assertEquals("bento-sort.notice.unresolved-family", refuse(request, cells).key());
            assertEquals(before, cells);
        }
    }

    @Test
    void bothLanguagesHaveTheClassificationReasonAndOneItemArgument() throws IOException {
        for (String language : List.of("en_us", "zh_cn")) {
            try (var resource = getClass().getResourceAsStream(
                    "/assets/bento-sort/lang/" + language + ".json")) {
                assertNotNull(resource, language);
                var text = JsonParser.parseString(new String(resource.readAllBytes(),
                        StandardCharsets.UTF_8)).getAsJsonObject();
                String reason = text.get("bento-sort.notice.unresolved-family").getAsString();
                assertEquals(1, reason.split("%s", -1).length - 1, language);
                assertNotEquals(text.get("bento-sort.notice.does-not-fit").getAsString(), reason);
            }
        }
    }
}
