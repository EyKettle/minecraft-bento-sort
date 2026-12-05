package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The screen that holds the settings a player changes with a click.
 *
 * <p>Only the settings that are a choice from a short list live here. A family list
 * is a table, and a table would become a screen of nested lists that says less than
 * the file it edits; the commands cover it. What is left is three choices — how the
 * width is cut, how fast clicks go out, how tightly a roomy container is packed —
 * which is exactly what a config screen is good at.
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
                .setTooltip(
                        Component.translatable("bento-sort.config.width-policy.tooltip.greedy"),
                        Component.translatable("bento-sort.config.width-policy.tooltip.even"))
                .setSaveConsumer(policy -> chosen[0] = policy)
                .build());

        ClickPace[] pace = {current.pace()};
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.pace"),
                        ClickPace.class,
                        current.pace())
                .setDefaultValue(() -> ClickPace.INSTANT)
                .setTooltip(
                        Component.translatable("bento-sort.config.pace.tooltip.instant"),
                        Component.translatable("bento-sort.config.pace.tooltip.paced"))
                .setSaveConsumer(chosenPace -> pace[0] = chosenPace)
                .build());

        CompactMode[] compact = {current.compact()};
        general.addEntry(entries
                .startEnumSelector(
                        Component.translatable("bento-sort.config.compact"),
                        CompactMode.class,
                        current.compact())
                .setDefaultValue(() -> CompactMode.AUTO)
                .setTooltip(
                        Component.translatable("bento-sort.config.compact.tooltip.auto"),
                        Component.translatable("bento-sort.config.compact.tooltip.family"),
                        Component.translatable("bento-sort.config.compact.tooltip.all"))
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

        builder.setSavingRunnable(() -> ModConfig.replace(
                current.withWidthPolicy(chosen[0])
                        .withPace(pace[0])
                        .withCompact(compact[0])
                        .withSortOnOpen(sortOnOpen[0])));
        return builder.build();
    }
}
