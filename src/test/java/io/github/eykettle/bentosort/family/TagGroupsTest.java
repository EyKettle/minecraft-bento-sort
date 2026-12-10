package io.github.eykettle.bentosort.family;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TagGroupsTest {

    @Test
    void equalTagsInEitherEnumerationChooseTheSameCompleteId() {
        for (List<String> order : List.of(
                List.of("c:ingots/metals", "c:ingots/iron"),
                List.of("c:ingots/iron", "c:ingots/metals"))) {
            assertEquals("iron", TagGroups.firstGroup(new LinkedHashSet<>(order),
                    List.of("c:ingots/")).orElseThrow());
        }
    }

    @Test
    void configuredPrefixOrderOutranksGlobalAlphabeticTagOrder() {
        assertEquals("zinc", TagGroups.firstGroup(
                Set.of("z:last/zinc", "a:first/iron"),
                List.of("z:last/", "a:first/")).orElseThrow());
    }

    @Test
    void aBarePrefixAndAnUnmatchedItemNameNoGroup() {
        assertTrue(TagGroups.firstGroup(Set.of("c:ingots/"),
                List.of("c:ingots/")).isEmpty());
        assertTrue(TagGroups.firstGroup(Set.of("other:iron"),
                List.of("c:ingots/")).isEmpty());
    }
}
