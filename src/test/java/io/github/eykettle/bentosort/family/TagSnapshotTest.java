package io.github.eykettle.bentosort.family;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class TagSnapshotTest {

    private static final ItemId IRON = ItemId.parse("iron_ingot");

    @Test
    void oneReadProducesAnIndependentReadOnlyValue() {
        Set<String> live = new HashSet<>(Set.of("c:ingots/iron"));
        AtomicInteger reads = new AtomicInteger();
        TagIndex source = item -> {
            reads.incrementAndGet();
            return live;
        };
        TagSnapshot snapshot = new TagSnapshot();
        Set<String> captured = snapshot.tagsOf(source, IRON);
        live.clear();
        live.add("c:ingots/metals");

        assertEquals(Set.of("c:ingots/iron"), captured);
        assertEquals(captured, snapshot.tagsOf(source, IRON));
        assertEquals(1, reads.get());
        assertThrows(UnsupportedOperationException.class,
                () -> captured.add("c:ingots/gold"));
    }

    @Test
    void theNextSnapshotSeesTheChangedSource() {
        AtomicReference<Set<String>> live = new AtomicReference<>(Set.of("c:ingots/iron"));
        AtomicInteger reads = new AtomicInteger();
        TagIndex source = item -> {
            reads.incrementAndGet();
            return live.get();
        };
        TagSnapshot first = new TagSnapshot();
        assertEquals(Set.of("c:ingots/iron"), first.tagsOf(source, IRON));
        live.set(Set.of("c:ingots/metals"));

        assertEquals(Set.of("c:ingots/iron"), first.tagsOf(source, IRON));
        assertEquals(Set.of("c:ingots/metals"), new TagSnapshot().tagsOf(source, IRON));
        assertEquals(2, reads.get());
    }

    @Test
    void equalSourceObjectsDoNotReplaceEachOthersValues() {
        TagIndex first = new EqualSource("c:ingots/iron");
        TagIndex second = new EqualSource("c:ingots/metals");
        assertEquals(first, second);
        TagSnapshot snapshot = new TagSnapshot();

        assertEquals(Set.of("c:ingots/iron"), snapshot.tagsOf(first, IRON));
        assertEquals(Set.of("c:ingots/metals"), snapshot.tagsOf(second, IRON));
    }

    private static final class EqualSource implements TagIndex {
        private final String tag;

        private EqualSource(String tag) {
            this.tag = tag;
        }

        @Override
        public Set<String> tagsOf(ItemId item) {
            return Set.of(tag);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof EqualSource;
        }

        @Override
        public int hashCode() {
            return 1;
        }
    }
}
