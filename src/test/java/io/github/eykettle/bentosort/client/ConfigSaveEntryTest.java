package io.github.eykettle.bentosort.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.config.ConfigStore;
import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigSaveEntryTest {

    private static final String OLD_FILE = "{\"widthPolicy\":\"GREEDY\",\"note\":\"keep 原文\"}\n";

    @TempDir
    Path directory;

    private Path oldFile() throws IOException {
        Path file = directory.resolve("bento-sort.json");
        Files.writeString(file, OLD_FILE, StandardCharsets.UTF_8);
        return file;
    }

    private ConfigStore failingStore(Path file) {
        return new ConfigStore(() -> file, item -> Set.of(), (temporary, json) -> {
            assertTrue(Files.isSameFile(file.getParent(), temporary.getParent()));
            assertOldFile(file);
            Files.writeString(temporary, "{partial", StandardCharsets.UTF_8);
            throw new IOException("controlled write failure");
        });
    }

    private void assertOldFile(Path file) throws IOException {
        assertArrayEquals(OLD_FILE.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(file));
    }

    private static CommandDispatcher<FabricClientCommandSource> dispatcher(ConfigStore store) {
        CommandDispatcher<FabricClientCommandSource> dispatcher = new CommandDispatcher<>();
        dispatcher.register(Commands.root(store));
        return dispatcher;
    }

    private static TranslatableContents translation(Component message) {
        return assertInstanceOf(TranslatableContents.class, message.getContents());
    }

    private static List<String> keys(List<Component> messages) {
        return messages.stream().map(message -> translation(message).getKey()).toList();
    }

    private static final class Capture {
        private final List<Component> feedback = new ArrayList<>();
        private final List<Component> errors = new ArrayList<>();

        private FabricClientCommandSource source() {
            return (FabricClientCommandSource) Proxy.newProxyInstance(
                    FabricClientCommandSource.class.getClassLoader(),
                    new Class<?>[]{FabricClientCommandSource.class}, (proxy, method, arguments) -> {
                        return switch (method.getName()) {
                            case "sendFeedback" -> {
                                feedback.add((Component) arguments[0]);
                                yield null;
                            }
                            case "sendError" -> {
                                errors.add((Component) arguments[0]);
                                yield null;
                            }
                            case "toString" -> "fixture-command-source";
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == arguments[0];
                            default -> throw new AssertionError("unexpected command-source call: " + method);
                        };
                    });
        }
    }

    @Test
    void theActualCommandReportsSessionOnlyAndKeepsThePriorFile() throws IOException, CommandSyntaxException {
        Path file = oldFile();
        ConfigStore store = failingStore(file);
        Capture capture = new Capture();

        assertEquals(1, dispatcher(store).execute("bentosort width even", capture.source()));
        assertEquals(RegionWidthPolicy.EVEN, store.current().widthPolicy());
        assertEquals(RegionWidthPolicy.EVEN, store.settings().widthPolicy());
        assertTrue(capture.feedback.isEmpty());
        assertEquals(List.of("bento-sort.notice.config-session-only"), keys(capture.errors));
        assertTrue(translation(capture.errors.getFirst()).getArgs()[0].toString()
                .contains("controlled write failure"));
        assertOldFile(file);
    }

    @Test
    void theActualCommandKeepsOneResponseAfterAReadableCommit() throws IOException, CommandSyntaxException {
        Path file = oldFile();
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of());
        Capture capture = new Capture();

        assertEquals(1, dispatcher(store).execute("bentosort pace PACED", capture.source()));
        assertEquals(List.of("bento-sort.command.pace-set"), keys(capture.feedback));
        assertTrue(capture.errors.isEmpty());
        LayoutConfig.Parsed read = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(read.isClean(), read.problems().toString());
        assertEquals(ClickPace.PACED, read.config().pace());
        assertEquals(store.current(), read.config());
    }

    @Test
    void everyMutationCommandUsesTheSamePersistenceAnswer() throws IOException, CommandSyntaxException {
        Path file = oldFile();
        ConfigStore store = failingStore(file);
        CommandDispatcher<FabricClientCommandSource> dispatcher = dispatcher(store);
        Capture capture = new Capture();
        FabricClientCommandSource source = capture.source();
        List<String> commands = List.of("width EVEN", "pace PACED", "compact FAMILY",
                "sort-on-open true", "deposit-mode ALWAYS", "sort-unknown false",
                "guard-bundles false", "family add metal", "family member metal iron_ingot",
                "family remove metal");
        for (String command : commands) {
            assertEquals(1, dispatcher.execute("bentosort " + command, source), command);
            assertOldFile(file);
        }
        assertTrue(capture.feedback.isEmpty());
        assertEquals(10, capture.errors.size());
        assertTrue(keys(capture.errors).stream()
                .allMatch(key -> key.equals("bento-sort.notice.config-session-only")));
        assertEquals(RegionWidthPolicy.EVEN, store.current().widthPolicy());
        assertEquals(ClickPace.PACED, store.current().pace());
        assertEquals(CompactMode.FAMILY, store.current().compact());
        assertTrue(store.current().sortOnOpen());
        assertEquals(DepositMode.ALWAYS, store.current().depositMode());
        assertFalse(store.current().sortUnknownMenus());
        assertFalse(store.current().guardBundles());
        assertTrue(store.current().families().isEmpty());
    }

    @Test
    void anInvalidCommandDoesNotWriteOrClaimASessionChange() throws IOException, CommandSyntaxException {
        Path file = oldFile();
        AtomicInteger writes = new AtomicInteger();
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of(), (temporary, json) -> {
            writes.incrementAndGet();
            throw new IOException("not supposed to write");
        });
        Capture capture = new Capture();
        assertEquals(0, dispatcher(store).execute("bentosort width diagonal", capture.source()));
        assertEquals(0, writes.get());
        assertTrue(capture.feedback.isEmpty());
        assertEquals(List.of("bento-sort.command.unknown-policy"), keys(capture.errors));
        assertEquals(RegionWidthPolicy.GREEDY, store.current().widthPolicy());
        assertOldFile(file);
    }

    @Test
    void theInstalledScreenSavingFactoryReportsSessionOnly() throws IOException {
        Path file = oldFile();
        ConfigStore store = failingStore(file);
        List<ConfigStore.SaveResult> results = new ArrayList<>();
        List<Component> notices = new ArrayList<>();
        Runnable save = ConfigScreen.saving(store,
                () -> LayoutConfig.defaults().withWidthPolicy(RegionWidthPolicy.EVEN), result -> {
                    results.add(result);
                    notices.add(ConfigFeedback.message(assertInstanceOf(ConfigStore.SessionOnly.class, result)));
                });
        assertOldFile(file);
        assertTrue(results.isEmpty());
        save.run();

        assertEquals(1, results.size());
        assertInstanceOf(ConfigStore.SessionOnly.class, results.getFirst());
        assertEquals(List.of("bento-sort.notice.config-session-only"), keys(notices));
        assertTrue(translation(notices.getFirst()).getArgs()[0].toString()
                .contains("controlled write failure"));
        assertEquals(RegionWidthPolicy.EVEN, store.current().widthPolicy());
        assertEquals(RegionWidthPolicy.EVEN, store.settings().widthPolicy());
        assertOldFile(file);
    }

    @Test
    void theInstalledScreenSavingFactoryDeliversAReadableSave() throws IOException {
        Path file = oldFile();
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of());
        List<ConfigStore.SaveResult> results = new ArrayList<>();
        ConfigScreen.saving(store, () -> LayoutConfig.defaults().withPace(ClickPace.PACED),
                results::add).run();

        assertEquals(List.of(ConfigStore.Saved.INSTANCE), results);
        LayoutConfig.Parsed read = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(read.isClean());
        assertEquals(ClickPace.PACED, read.config().pace());
        assertEquals(store.current(), read.config());
    }

    @Test
    void successfulScreenSaveDoesNotNeedAClientNotification() {
        assertDoesNotThrow(() -> ConfigFeedback.screen(ConfigStore.Saved.INSTANCE));
    }

    @Test
    void theSavingCallbackReadsItsNextValuesOnlyWhenInvoked() throws IOException {
        Path file = oldFile();
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of());
        AtomicInteger reads = new AtomicInteger();
        AtomicReference<LayoutConfig> next = new AtomicReference<>(
                LayoutConfig.defaults().withWidthPolicy(RegionWidthPolicy.EVEN));
        List<ConfigStore.SaveResult> results = new ArrayList<>();
        Runnable save = ConfigScreen.saving(store, () -> {
            reads.incrementAndGet();
            return next.get();
        }, results::add);
        assertEquals(0, reads.get());
        assertOldFile(file);
        next.set(LayoutConfig.defaults().withPace(ClickPace.PACED));
        save.run();

        assertEquals(1, reads.get());
        assertEquals(ClickPace.PACED, store.current().pace());
        assertEquals(RegionWidthPolicy.GREEDY, store.current().widthPolicy());
        assertEquals(List.of(ConfigStore.Saved.INSTANCE), results);
    }

    @Test
    void theTwoNewCommandsChangeAndPersistOnlyTheirOwnOption() throws Exception {
        Path file = oldFile();
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of());
        Capture capture = new Capture();
        var dispatcher = dispatcher(store);
        var source = capture.source();
        assertEquals(1, dispatcher.execute("bentosort always-deposit true", source));
        assertFalse(store.current().differentialSort());
        assertTrue(store.current().alwaysDeposit());
        assertEquals(1, dispatcher.execute("bentosort differential-sort true", source));
        assertTrue(store.current().differentialSort());
        assertTrue(store.current().alwaysDeposit());
        assertEquals(1, dispatcher.execute("bentosort always-deposit false", source));
        assertTrue(store.current().differentialSort());
        assertFalse(store.current().alwaysDeposit());
        assertEquals(DepositMode.OFF, store.current().depositMode());
        assertEquals(List.of("bento-sort.command.always-deposit-on",
                "bento-sort.command.differential-sort-on", "bento-sort.command.always-deposit-off"),
                keys(capture.feedback));
        assertTrue(capture.errors.isEmpty());
        LayoutConfig.Parsed read = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(read.isClean());
        assertEquals(store.current(), read.config());
    }

    @Test
    void oldCommandsKeepBothNewOptions() throws Exception {
        Path file = oldFile();
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of());
        assertTrue(store.replace(LayoutConfig.defaults().withDifferentialSort(true)
                .withAlwaysDeposit(true)).persisted());
        var dispatcher = dispatcher(store);
        Capture capture = new Capture();
        var source = capture.source();
        for (String command : List.of("width EVEN", "pace PACED", "compact FAMILY",
                "sort-on-open true", "deposit-mode ALWAYS", "sort-unknown false",
                "guard-bundles false", "family add metal", "family member metal iron_ingot",
                "family remove metal")) {
            assertEquals(1, dispatcher.execute("bentosort " + command, source), command);
            assertTrue(store.current().differentialSort(), command);
            assertTrue(store.current().alwaysDeposit(), command);
        }
        assertTrue(capture.errors.isEmpty());
        assertEquals(store.current(), LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8)).config());
    }

    @Test
    void failedNewCommandSavesKeepBothSessionOptionsAndOldBytes() throws Exception {
        Path file = oldFile();
        ConfigStore store = failingStore(file);
        Capture capture = new Capture();
        var dispatcher = dispatcher(store);
        var source = capture.source();
        assertEquals(1, dispatcher.execute("bentosort differential-sort true", source));
        assertEquals(1, dispatcher.execute("bentosort always-deposit true", source));
        assertTrue(store.current().differentialSort());
        assertTrue(store.current().alwaysDeposit());
        assertTrue(capture.feedback.isEmpty());
        assertEquals(List.of("bento-sort.notice.config-session-only",
                "bento-sort.notice.config-session-only"), keys(capture.errors));
        assertOldFile(file);
    }

    @Test
    void theScreenSavingFactoryPersistsTheTwoOptionsIndependently() throws Exception {
        Path file = oldFile();
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of());
        LayoutConfig expected = LayoutConfig.defaults().withDifferentialSort(true).withAlwaysDeposit(false);
        List<ConfigStore.SaveResult> results = new ArrayList<>();
        ConfigScreen.saving(store, () -> expected, results::add).run();
        assertEquals(List.of(ConfigStore.Saved.INSTANCE), results);
        LayoutConfig.Parsed read = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(read.isClean());
        assertEquals(expected, read.config());
        assertEquals(expected, store.current());
    }

    @Test
    void failedScreenSaveKeepsTheChosenOptionsForThisSessionOnly() throws Exception {
        Path file = oldFile();
        ConfigStore store = failingStore(file);
        LayoutConfig expected = LayoutConfig.defaults().withDifferentialSort(false).withAlwaysDeposit(true);
        List<Component> notices = new ArrayList<>();
        ConfigScreen.saving(store, () -> expected,
                result -> notices.add(ConfigFeedback.message(
                        assertInstanceOf(ConfigStore.SessionOnly.class, result)))).run();
        assertEquals(List.of("bento-sort.notice.config-session-only"), keys(notices));
        assertEquals(expected, store.current());
        assertOldFile(file);
    }

    @Test
    void bothLanguagesProvideIndependentDepositOptionText() throws Exception {
        for (String language : List.of("en_us", "zh_cn")) {
            try (var stream = getClass().getResourceAsStream("/assets/bento-sort/lang/" + language + ".json")) {
                assertNotNull(stream, language);
                JsonObject text = JsonParser.parseString(new String(stream.readAllBytes(),
                        StandardCharsets.UTF_8)).getAsJsonObject();
                for (String key : List.of("bento-sort.config.differential-sort",
                        "bento-sort.config.differential-sort.tooltip", "bento-sort.config.always-deposit",
                        "bento-sort.config.always-deposit.tooltip", "bento-sort.command.differential-sort-on",
                        "bento-sort.command.differential-sort-off", "bento-sort.command.always-deposit-on",
                        "bento-sort.command.always-deposit-off")) {
                    assertTrue(text.has(key), language + ":" + key);
                    assertFalse(text.get(key).getAsString().isBlank(), key);
                }
                String always = text.get("bento-sort.config.always-deposit").getAsString();
                assertNotEquals(always, text.get("bento-sort.config.deposit-mode.choice.always").getAsString());
            }
        }
    }

    @Test
    void bothLanguagesProvideThePersistenceFailureMessage() throws IOException {
        for (String language : List.of("en_us", "zh_cn")) {
            try (var stream = getClass().getResourceAsStream("/assets/bento-sort/lang/" + language + ".json")) {
                assertNotNull(stream, language);
                JsonObject text = JsonParser.parseString(new String(stream.readAllBytes(),
                        StandardCharsets.UTF_8)).getAsJsonObject();
                String key = "bento-sort.notice.config-session-only";
                assertTrue(text.has(key), language);
                String session = text.get(key).getAsString();
                assertFalse(session.isBlank(), language);
                assertEquals(1, session.split("%s", -1).length - 1);
            }
        }
    }
}
