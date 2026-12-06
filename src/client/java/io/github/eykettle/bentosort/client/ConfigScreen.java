package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.config.FamilyLines;
import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import java.util.ArrayList;
import java.util.List;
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

    /** The screen, with the current configuration already in it. */
    static Screen build(Screen parent) {
        LayoutConfig current = ModConfig.current();
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("bento-sort.config.title"));
        ConfigEntryBuilder entries = builder.entryBuilder();
        ConfigCategory general = builder.getOrCreateCategory(
                Component.translatable("bento-sort.config.category.general"));

        RegionWidthPolicy[] chosen = {current.widthPolicy()};
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.width-policy"),
                        RegionWidthPolicy.class,
                        current.widthPolicy())
                .setDefaultValue(() -> RegionWidthPolicy.GREEDY)
                .setEnumNameProvider(Choices::labelOf)
                .setTooltip(Choices.helpFor(
                        RegionWidthPolicy.values(), "bento-sort.config.width-policy.tooltip."))
                .setSaveConsumer(policy -> chosen[0] = policy)
                .build());

        ClickPace[] pace = {current.pace()};
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.pace"),
                        ClickPace.class,
                        current.pace())
                .setDefaultValue(() -> ClickPace.INSTANT)
                .setEnumNameProvider(Choices::labelOf)
                .setTooltip(Choices.helpFor(
                        ClickPace.values(), "bento-sort.config.pace.tooltip."))
                .setSaveConsumer(chosenPace -> pace[0] = chosenPace)
                .build());

        CompactMode[] compact = {current.compact()};
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.compact"),
                        CompactMode.class,
                        current.compact())
                .setDefaultValue(() -> CompactMode.AUTO)
                .setEnumNameProvider(Choices::labelOf)
                .setTooltip(Choices.helpFor(
                        CompactMode.values(), "bento-sort.config.compact.tooltip."))
                .setSaveConsumer(chosenMode -> compact[0] = chosenMode)
                .build());

        boolean[] sortOnOpen = {current.sortOnOpen()};
        general.addEntry(entries
                .startBooleanToggle(
                        Component.translatable("bento-sort.config.sort-on-open"),
                        current.sortOnOpen())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("bento-sort.config.sort-on-open.tooltip"))
                .setSaveConsumer(on -> sortOnOpen[0] = on)
                .build());

        DepositMode[] depositMode = {current.depositMode()};
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.deposit-mode"),
                        DepositMode.class,
                        current.depositMode())
                .setDefaultValue(() -> DepositMode.OFF)
                .setEnumNameProvider(Choices::labelOf)
                .setTooltip(Choices.helpFor(
                        DepositMode.values(), "bento-sort.config.deposit-mode.tooltip."))
                .setSaveConsumer(chosenMode -> depositMode[0] = chosenMode)
                .build());

        boolean[] sortUnknown = {current.sortUnknownMenus()};
        general.addEntry(entries
                .startBooleanToggle(
                        Component.translatable("bento-sort.config.sort-unknown"),
                        current.sortUnknownMenus())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("bento-sort.config.sort-unknown.tooltip"))
                .setSaveConsumer(on -> sortUnknown[0] = on)
                .build());

        List<String>[] familyLines = new List[]{FamilyLines.writeAll(current.families())};
        general.addEntry(entries
                .startStrList(
                        Component.translatable("bento-sort.config.families"),
                        familyLines[0])
                .setDefaultValue(List.of())
                .setExpanded(true)
                .setAddButtonTooltip(Component.translatable("bento-sort.config.families.add"))
                .setRemoveButtonTooltip(Component.translatable("bento-sort.config.families.remove"))
                .setCellErrorSupplier(line -> FamilyLines.problemWith(line)
                        .map(Component::literal))
                .setTooltip(Component.translatable("bento-sort.config.families.tooltip"))
                .setSaveConsumer(lines -> familyLines[0] = List.copyOf(lines))
                .build());

        builder.setSavingRunnable(() -> {
            // A line that cannot be read is shown beside itself while it is being
            // typed, and is dropped here rather than failing the save: the rest of the
            // table is still what the player arranged, and the same rule the file
            // reader follows. A line left blank is dropped silently, because Add
            // produces one.
            List<LayoutConfig.FamilyEntry> families =
                    FamilyLines.read(familyLines[0], new ArrayList<>());
            LayoutConfig next = current.withWidthPolicy(chosen[0])
                    .withPace(pace[0])
                    .withCompact(compact[0])
                    .withSortOnOpen(sortOnOpen[0])
                    .withDepositMode(depositMode[0])
                    .withSortUnknownMenus(sortUnknown[0])
                    .withFamilies(families);
            ModConfig.replace(next);
        });
        return builder.build();
    }
}
