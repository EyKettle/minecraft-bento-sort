package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.config.FamilyLines;
import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The screen that holds the settings a player changes with a click.
 *
 * <p>A value that is one of a few choices is an entry; a family table is a list of
 * lines, because Cloth Config's list entry already has the add and remove buttons a
 * family table needs. Both are edited here, and both go through the same save, so a
 * player never has to learn a second way to change the mod.
 *
 * <p>This class touches Cloth Config, so nothing may load it until
 * {@link OptionalScreens} has seen that Cloth Config is installed. That is why the
 * class is package-private and every caller goes through that guard: a class
 * referencing a missing library fails when it is loaded, and loading is what the
 * guard is for.
 */
final class ConfigScreen {

    private ConfigScreen() {
    }

    /**
     * A value an entry writes into and the save reads back.
     *
     * <p>Cloth Config hands each entry a consumer while the screen is being built, and
     * asks for the result when the player saves. Something has to stand between those
     * two moments, and a lambda cannot write to a local. A one-element array would do
     * the same job, but an array of a generic type cannot be created without discarding
     * its type parameter; a named holder keeps it.
     */
    private static final class Slot<T> {

        private T value;

        private Slot(T value) {
            this.value = value;
        }

        private T get() {
            return value;
        }

        private void set(T value) {
            this.value = value;
        }
    }

    /** The screen, with the current configuration already in it. */
    static Screen build(Screen parent) {
        LayoutConfig current = ModConfig.current();
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("bento-sort.config.title"));
        ConfigEntryBuilder entries = builder.entryBuilder();
        ConfigCategory general = builder.getOrCreateCategory(
                Component.translatable("bento-sort.config.category.general"));

        Slot<RegionWidthPolicy> chosen = new Slot<>(current.widthPolicy());
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.width-policy"),
                        RegionWidthPolicy.class,
                        current.widthPolicy())
                .setDefaultValue(() -> RegionWidthPolicy.GREEDY)
                .setEnumNameProvider(Choices::labelOf)
                .setTooltip(Choices.helpFor(
                        RegionWidthPolicy.values(), "bento-sort.config.width-policy.tooltip."))
                .setSaveConsumer(chosen::set)
                .build());

        Slot<ClickPace> pace = new Slot<>(current.pace());
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.pace"),
                        ClickPace.class,
                        current.pace())
                .setDefaultValue(() -> ClickPace.INSTANT)
                .setEnumNameProvider(Choices::labelOf)
                .setTooltip(Choices.helpFor(
                        ClickPace.values(), "bento-sort.config.pace.tooltip."))
                .setSaveConsumer(pace::set)
                .build());

        Slot<CompactMode> compact = new Slot<>(current.compact());
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.compact"),
                        CompactMode.class,
                        current.compact())
                .setDefaultValue(() -> CompactMode.AUTO)
                .setEnumNameProvider(Choices::labelOf)
                .setTooltip(Choices.helpFor(
                        CompactMode.values(), "bento-sort.config.compact.tooltip."))
                .setSaveConsumer(compact::set)
                .build());

        Slot<Boolean> sortOnOpen = new Slot<>(current.sortOnOpen());
        general.addEntry(entries
                .startBooleanToggle(
                        Component.translatable("bento-sort.config.sort-on-open"),
                        current.sortOnOpen())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("bento-sort.config.sort-on-open.tooltip"))
                .setSaveConsumer(sortOnOpen::set)
                .build());

        Slot<DepositMode> depositMode = new Slot<>(current.depositMode());
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.deposit-mode"),
                        DepositMode.class,
                        current.depositMode())
                .setDefaultValue(() -> DepositMode.OFF)
                .setEnumNameProvider(Choices::labelOf)
                .setTooltip(Choices.helpFor(
                        DepositMode.values(), "bento-sort.config.deposit-mode.tooltip."))
                .setSaveConsumer(depositMode::set)
                .build());

        Slot<Boolean> sortUnknown = new Slot<>(current.sortUnknownMenus());
        general.addEntry(entries
                .startBooleanToggle(
                        Component.translatable("bento-sort.config.sort-unknown"),
                        current.sortUnknownMenus())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("bento-sort.config.sort-unknown.tooltip"))
                .setSaveConsumer(sortUnknown::set)
                .build());

        Slot<Boolean> guardBundles = new Slot<>(current.guardBundles());
        general.addEntry(entries
                .startBooleanToggle(
                        Component.translatable("bento-sort.config.guard-bundles"),
                        current.guardBundles())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("bento-sort.config.guard-bundles.tooltip"))
                .setSaveConsumer(guardBundles::set)
                .build());

        Slot<List<String>> familyLines = new Slot<>(FamilyLines.writeAll(current.families()));
        general.addEntry(entries
                .startStrList(
                        Component.translatable("bento-sort.config.families"),
                        familyLines.get())
                .setDefaultValue(List.of())
                .setExpanded(true)
                .setAddButtonTooltip(Component.translatable("bento-sort.config.families.add"))
                .setRemoveButtonTooltip(Component.translatable("bento-sort.config.families.remove"))
                .setTooltipSupplier(ConfigScreen::familyTooltip)
                .setSaveConsumer(lines -> familyLines.set(List.copyOf(lines)))
                .build());

        builder.setSavingRunnable(() -> {
            // Invalid members are warnings in the list tooltip so valid entries can still save.
            List<LayoutConfig.FamilyEntry> families =
                    FamilyLines.read(familyLines.get(), new ArrayList<>());
            LayoutConfig next = current.withWidthPolicy(chosen.get())
                    .withPace(pace.get())
                    .withCompact(compact.get())
                    .withSortOnOpen(sortOnOpen.get())
                    .withDepositMode(depositMode.get())
                    .withSortUnknownMenus(sortUnknown.get())
                    .withGuardBundles(guardBundles.get())
                    .withFamilies(families);
            ModConfig.replace(next);
        });
        return builder.build();
    }

    private static Optional<Component[]> familyTooltip(List<String> lines) {
        List<String> problems = new ArrayList<>();
        FamilyLines.read(lines, problems);
        List<Component> help = new ArrayList<>();
        help.add(Component.translatable("bento-sort.config.families.tooltip"));
        if (!problems.isEmpty()) {
            help.add(Component.translatable("bento-sort.config.families.skipped"));
            problems.stream().map(Component::literal).forEach(help::add);
        }
        return Optional.of(help.toArray(Component[]::new));
    }
}
