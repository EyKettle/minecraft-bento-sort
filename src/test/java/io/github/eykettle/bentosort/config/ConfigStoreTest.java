package io.github.eykettle.bentosort.config;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.ItemGroups;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigStoreTest {

    private static final String OLD_FILE = "{\"widthPolicy\":\"GREEDY\",\"note\":\"keep 原文\"}\n";

    @TempDir
    Path directory;

    private Path oldFile() throws IOException {
        Path file = directory.resolve("bento-sort.json");
        Files.writeString(file, OLD_FILE, StandardCharsets.UTF_8);
        return file;
    }

    private ConfigStore store(Path file) {
        return new ConfigStore(() -> file, item -> Set.of());
    }

    private void assertOldFile(Path file) throws IOException {
        assertArrayEquals(OLD_FILE.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(file));
    }

    private void assertOnlyFile(Path file) throws IOException {
        try (var files = Files.list(file.getParent())) {
            assertEquals(List.of(file), files.toList());
        }
    }

    @Test
    void aCompletedSaveReadsBackTheExpectedSettings() throws IOException {
        Path file = oldFile();
        ConfigStore store = store(file);
        LayoutConfig next = LayoutConfig.defaults().withWidthPolicy(RegionWidthPolicy.EVEN)
                .withPace(ClickPace.PACED);

        assertSame(ConfigStore.Saved.INSTANCE, store.replace(next));
        LayoutConfig.Parsed read = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(read.isClean(), read.problems().toString());
        assertEquals(next, read.config());
        assertEquals(RegionWidthPolicy.EVEN, read.config().widthPolicy());
        assertEquals(ClickPace.PACED, read.config().pace());
        assertEquals(next, store.current());
        assertTrue(store.problems().isEmpty());
        assertOnlyFile(file);
    }

    @Test
    void aPartialTemporaryWriteKeepsOldBytesAndTheChangedSession() throws IOException {
        Path file = oldFile();
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of(), (temporary, json) -> {
            assertTrue(Files.isSameFile(file.getParent(), temporary.getParent()));
            assertOldFile(file);
            Files.writeString(temporary, "{partial", StandardCharsets.UTF_8);
            throw new IOException("controlled write failure");
        });
        var result = assertInstanceOf(ConfigStore.SessionOnly.class,
                store.replace(LayoutConfig.defaults().withWidthPolicy(RegionWidthPolicy.EVEN)));

        assertFalse(result.persisted());
        assertEquals(RegionWidthPolicy.EVEN, store.current().widthPolicy());
        assertEquals(RegionWidthPolicy.EVEN, store.settings().widthPolicy());
        assertTrue(result.problems().getFirst().contains("controlled write failure"));
        assertEquals(result.problems(), store.problems());
        assertOldFile(file);
        assertOnlyFile(file);
    }

    @Test
    void firstLoadCreatesAReadableDefaultFile() throws IOException {
        Path file = directory.resolve("new/config/bento-sort.json");
        ConfigStore store = store(file);

        assertTrue(store.load().isEmpty());
        LayoutConfig.Parsed read = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(read.isClean());
        assertEquals(LayoutConfig.defaults(), read.config());
        assertEquals(RegionWidthPolicy.GREEDY, read.config().widthPolicy());
        assertEquals(ClickPace.INSTANT, read.config().pace());
        assertOnlyFile(file);
    }

    @Test
    void brokenJsonIsReportedWithoutReplacingItsText() throws IOException {
        Path file = directory.resolve("bento-sort.json");
        String broken = "{\"widthPolicy\":";
        Files.writeString(file, broken, StandardCharsets.UTF_8);
        ConfigStore store = store(file);

        assertFalse(store.load().isEmpty());
        assertEquals(LayoutConfig.defaults(), store.current());
        assertEquals(broken, Files.readString(file, StandardCharsets.UTF_8));
        assertOnlyFile(file);
    }

    @Test
    void partialParsingKeepsTheUsableValueAndDoesNotRewriteTheFile() throws IOException {
        Path file = directory.resolve("bento-sort.json");
        String written = "{\"widthPolicy\":\"EVEN\",\"pace\":3}";
        Files.writeString(file, written, StandardCharsets.UTF_8);
        ConfigStore store = store(file);

        assertFalse(store.load().isEmpty());
        assertEquals(RegionWidthPolicy.EVEN, store.current().widthPolicy());
        assertEquals(ClickPace.INSTANT, store.current().pace());
        assertEquals(written, Files.readString(file, StandardCharsets.UTF_8));
        assertOnlyFile(file);
    }

    @Test
    void anUnreadableFileLocationIsNotReplacedWithDefaults() throws IOException {
        Path file = directory.resolve("bento-sort.json");
        Files.createDirectory(file);
        ConfigStore store = store(file);

        assertFalse(store.load().isEmpty());
        assertEquals(LayoutConfig.defaults(), store.current());
        assertTrue(Files.isDirectory(file));
        try (var children = Files.list(file)) {
            assertEquals(0, children.count());
        }
    }

    @Test
    void cleanupFailureIsReportedAlongsideTheWriteFailure() throws IOException {
        Path file = oldFile();
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of(), (temporary, json) -> {
            Files.delete(temporary);
            Files.createDirectory(temporary);
            Files.writeString(temporary.resolve("leftover"), json, StandardCharsets.UTF_8);
            throw new IOException("controlled write failure");
        });
        var result = assertInstanceOf(ConfigStore.SessionOnly.class,
                store.replace(LayoutConfig.defaults().withPace(ClickPace.PACED)));

        assertEquals(2, result.problems().size());
        assertTrue(result.problems().get(0).contains("controlled write failure"));
        assertTrue(result.problems().get(1).contains("could not remove temporary file"));
        assertOldFile(file);
        assertEquals(ClickPace.PACED, store.current().pace());
    }

    @Test
    void savingThroughALinkKeepsItAndUpdatesItsActualFile() throws IOException {
        Path actual = directory.resolve("actual.json");
        Files.writeString(actual, OLD_FILE, StandardCharsets.UTF_8);
        Path link = directory.resolve("bento-sort.json");
        Files.createSymbolicLink(link, actual.getFileName());
        ConfigStore store = store(link);

        assertSame(ConfigStore.Saved.INSTANCE,
                store.replace(LayoutConfig.defaults().withWidthPolicy(RegionWidthPolicy.EVEN)));
        assertTrue(Files.isSymbolicLink(link));
        assertEquals(actual.getFileName(), Files.readSymbolicLink(link));
        assertEquals(RegionWidthPolicy.EVEN,
                LayoutConfig.parse(Files.readString(actual, StandardCharsets.UTF_8)).config().widthPolicy());
    }

    @Test
    void aBrokenLinkIsNotTreatedAsAnAbsentConfiguration() throws IOException {
        Path actual = directory.resolve("absent.json");
        Path link = directory.resolve("bento-sort.json");
        Files.createSymbolicLink(link, actual.getFileName());
        ConfigStore store = store(link);

        assertFalse(store.load().isEmpty());
        assertInstanceOf(ConfigStore.SessionOnly.class,
                store.replace(LayoutConfig.defaults().withPace(ClickPace.PACED)));
        assertTrue(Files.isSymbolicLink(link));
        assertEquals(actual.getFileName(), Files.readSymbolicLink(link));
        assertFalse(Files.exists(actual));
        assertEquals(ClickPace.PACED, store.current().pace());
    }

    @Test
    void outcomesCannotClaimAnUnexplainedOrMutableFailure() {
        assertThrows(IllegalArgumentException.class, () -> new ConfigStore.SessionOnly(List.of()));
        List<String> original = new ArrayList<>(List.of("failure"));
        var result = new ConfigStore.SessionOnly(original);
        original.clear();
        assertEquals(List.of("failure"), result.problems());
        assertThrows(UnsupportedOperationException.class, () -> result.problems().add("other"));
        assertTrue(ConfigStore.Saved.INSTANCE.persisted());
        assertTrue(ConfigStore.Saved.INSTANCE.problems().isEmpty());
    }

    @Test
    void changingPageSourcesDoesNotReadOrWriteTheConfiguration() throws IOException {
        Path file = directory.resolve("bento-sort.json");
        Files.writeString(file, "{\"widthPolicy\":\"EVEN\"}", StandardCharsets.UTF_8);
        AtomicInteger paths = new AtomicInteger();
        ConfigStore store = new ConfigStore(() -> {
            paths.incrementAndGet();
            return file;
        }, item -> Set.of());
        ItemGroups first = item -> Set.of("first");
        store.usePages(first);
        assertEquals(0, paths.get());
        assertSame(first, store.settings().itemGroups());
        assertTrue(store.load().isEmpty());
        assertEquals(1, paths.get());
        ItemGroups second = item -> Set.of("second");
        store.usePages(second);
        assertEquals(1, paths.get());
        assertSame(second, store.pages());
        assertSame(second, store.settings().itemGroups());
        assertEquals(RegionWidthPolicy.EVEN, store.settings().widthPolicy());
    }

    @Test
    void aLaterSuccessfulSaveClearsProblemsWithoutLosingTheSessionChange() throws IOException {
        Path file = oldFile();
        AtomicBoolean fail = new AtomicBoolean(true);
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of(), (temporary, json) -> {
            Files.writeString(temporary, json, StandardCharsets.UTF_8);
            if (fail.get()) {
                throw new IOException("controlled write failure");
            }
        });
        assertInstanceOf(ConfigStore.SessionOnly.class,
                store.replace(LayoutConfig.defaults().withWidthPolicy(RegionWidthPolicy.EVEN)));
        assertOldFile(file);
        fail.set(false);
        assertSame(ConfigStore.Saved.INSTANCE, store.replace(store.current().withPace(ClickPace.PACED)));
        assertTrue(store.problems().isEmpty());
        LayoutConfig read = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8)).config();
        assertEquals(RegionWidthPolicy.EVEN, read.widthPolicy());
        assertEquals(ClickPace.PACED, read.pace());
        assertOnlyFile(file);
    }
}
