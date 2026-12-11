package io.github.eykettle.bentosort.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DifferentialConfigTest {
    @TempDir
    Path directory;

    @Test
    void freshAndExistingFilesKeepBothOptInsOff() {
        LayoutConfig defaults = LayoutConfig.defaults();
        assertFalse(defaults.differentialSort());
        assertFalse(defaults.alwaysDeposit());
        for (String json : List.of("{}", "{\"widthPolicy\":\"EVEN\",\"depositMode\":\"ALWAYS\"}")) {
            LayoutConfig.Parsed read = LayoutConfig.parse(json);
            assertTrue(read.isClean(), read.problems().toString());
            assertFalse(read.config().differentialSort());
            assertFalse(read.config().alwaysDeposit());
        }
        LayoutConfig oldCall = new LayoutConfig(defaults.widthPolicy(), defaults.pace(),
                defaults.compact(), defaults.sortOnOpen(), defaults.depositMode(),
                defaults.sortUnknownMenus(), defaults.guardBundles(), defaults.resolveByTag(),
                defaults.resolveByTable(), defaults.resolveByName(), defaults.tagPrefixes(), defaults.families());
        assertEquals(defaults, oldCall);
    }

    @ParameterizedTest
    @CsvSource({"false,false", "true,false", "false,true", "true,true"})
    void bothValuesRoundTripIndependently(boolean differential, boolean always) {
        LayoutConfig expected = LayoutConfig.defaults().withWidthPolicy(RegionWidthPolicy.EVEN)
                .withDepositMode(DepositMode.PERFORMANCE)
                .withDifferentialSort(differential).withAlwaysDeposit(always);
        LayoutConfig.Parsed read = LayoutConfig.parse(expected.toJson());
        assertTrue(read.isClean(), read.problems().toString());
        assertEquals(expected, read.config());
        assertEquals(differential, read.config().differentialSort());
        assertEquals(always, read.config().alwaysDeposit());
    }

    @Test
    void aBadValueDoesNotCostTheOtherSetting() {
        LayoutConfig.Parsed first = LayoutConfig.parse("{\"differentialSort\":\"yes\",\"alwaysDeposit\":true}");
        assertEquals(1, first.problems().size());
        assertTrue(first.problems().getFirst().contains("differentialSort"));
        assertFalse(first.config().differentialSort());
        assertTrue(first.config().alwaysDeposit());
        LayoutConfig.Parsed second = LayoutConfig.parse("{\"differentialSort\":true,\"alwaysDeposit\":1}");
        assertEquals(1, second.problems().size());
        assertTrue(second.problems().getFirst().contains("alwaysDeposit"));
        assertTrue(second.config().differentialSort());
        assertFalse(second.config().alwaysDeposit());
    }

    @Test
    void everyOldCopyKeepsBothNewValues() {
        LayoutConfig current = LayoutConfig.defaults().withDifferentialSort(true).withAlwaysDeposit(true);
        List<UnaryOperator<LayoutConfig>> copies = List.of(
                value -> value.withWidthPolicy(RegionWidthPolicy.EVEN),
                value -> value.withPace(ClickPace.PACED),
                value -> value.withCompact(CompactMode.FAMILY),
                value -> value.withSortOnOpen(true),
                value -> value.withDepositMode(DepositMode.ALWAYS),
                value -> value.withSortUnknownMenus(false),
                value -> value.withGuardBundles(false),
                value -> value.withFamilies(List.of(new LayoutConfig.FamilyEntry(FamilyId.of("metal"), List.of()))));
        for (UnaryOperator<LayoutConfig> copy : copies) {
            LayoutConfig next = copy.apply(current);
            assertTrue(next.differentialSort());
            assertTrue(next.alwaysDeposit());
        }
        assertTrue(current.differentialSort() && current.alwaysDeposit());
    }

    @Test
    void changingEitherOptInKeepsEveryOtherSetting() {
        LayoutConfig current = LayoutConfig.defaults().withWidthPolicy(RegionWidthPolicy.EVEN)
                .withPace(ClickPace.PACED).withCompact(CompactMode.FAMILY)
                .withDepositMode(DepositMode.ALWAYS);
        assertEquals(current, current.withDifferentialSort(true).withDifferentialSort(false));
        assertEquals(current, current.withAlwaysDeposit(true).withAlwaysDeposit(false));
        assertTrue(current.withAlwaysDeposit(true).withDifferentialSort(false).alwaysDeposit());
        assertTrue(current.withDifferentialSort(true).withAlwaysDeposit(false).differentialSort());
    }

    @Test
    void theSharedStorePersistsIndependentChangesAndFreshDefaults() throws Exception {
        Path file = directory.resolve("bento-sort.json");
        ConfigStore store = new ConfigStore(() -> file, item -> Set.of());
        assertTrue(store.load().isEmpty());
        LayoutConfig.Parsed fresh = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(fresh.isClean());
        assertFalse(fresh.config().differentialSort());
        assertFalse(fresh.config().alwaysDeposit());
        assertTrue(store.replace(store.current().withDifferentialSort(true)).persisted());
        LayoutConfig.Parsed first = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(first.config().differentialSort());
        assertFalse(first.config().alwaysDeposit());
        assertTrue(store.replace(store.current().withDifferentialSort(false).withAlwaysDeposit(true)).persisted());
        LayoutConfig.Parsed second = LayoutConfig.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(second.isClean());
        assertFalse(second.config().differentialSort());
        assertTrue(second.config().alwaysDeposit());
        assertEquals(store.current(), second.config());
    }
}
