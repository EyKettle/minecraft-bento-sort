package io.github.eykettle.bentosort.client;

import com.google.gson.JsonParseException;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Keeps the player's layout configuration on disk.
 *
 * <p>The file is read once when the client starts and rewritten only when a command
 * changes it. Reading it on every sort would put a disk read in the middle of a key
 * press, and a player who edits the file by hand while the game is running is asking
 * for the game's copy to win until they reload it.
 *
 * <p>A file that cannot be read is not replaced: a player who mistyped one bracket
 * should find their text still there to fix, not a fresh default written over it.
 */
final class ModConfig {

    private static final String FILE_NAME = "bento-sort.json";

    /** The game's category pages, which the configuration cannot be read without. */
    private static ItemGroups pages = ItemGroups.NONE;

    private static LayoutConfig config = LayoutConfig.defaults();
    private static LayoutSettings settings = config.toSettings(item -> Set.of(),
            ItemGroups.NONE);
    private static List<String> problems = List.of();

    private ModConfig() {
    }

    /**
     * Tells the configuration where the game's category pages are.
     *
     * <p>Called once at client start, before the file is read: a configuration is
     * turned into settings when it is loaded, and settings carry the pages so a sort
     * never has to ask the game what an item is. A load that has already happened is
     * redone, so a file read before this call does not keep the empty pages.
     */
    static void usePages(ItemGroups source) {
        pages = source;
        settings = config.toSettings(Stacks::tagsOf, pages);
    }

    /** The pages the loaded configuration was built with. */
    static ItemGroups pages() {
        return pages;
    }

    /** The settings every sort should use. */
    static LayoutSettings settings() {
        return settings;
    }

    /** How fast a plan's clicks go out. */
    static ClickPace pace() {
        return config.pace();
    }

    /** Whether a sort keeps container items where they are instead of clicking them. */
    static boolean guardBundles() {
        return config.guardBundles();
    }

    /** What could not be read the last time the file was read. */
    static List<String> problems() {
        return problems;
    }

    /**
     * Reads the configuration, writing the default file when none exists yet.
     *
     * @return what could not be read, which the caller reports to the player
     */
    static List<String> load() {
        Path path = path();
        if (!Files.exists(path)) {
            config = LayoutConfig.defaults();
            settings = config.toSettings(Stacks::tagsOf, pages);
            problems = List.of();
            write();
            return problems;
        }
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            LayoutConfig.Parsed parsed = LayoutConfig.parse(text);
            config = parsed.config();
            problems = parsed.problems();
            settings = config.toSettings(Stacks::tagsOf, pages);
        } catch (IOException e) {
            problems = List.of("could not read " + FILE_NAME + ": " + e.getMessage());
            config = LayoutConfig.defaults();
            settings = config.toSettings(Stacks::tagsOf, pages);
        }
        return problems;
    }

    /**
     * Replaces the configuration and writes it out.
     *
     * <p>Writing is attempted only after the settings are swapped, so a command that
     * changes something still takes effect for the rest of the session even on a
     * read-only game directory.
     */
    static void replace(LayoutConfig next) {
        config = next;
        settings = next.toSettings(Stacks::tagsOf, pages);
        problems = List.of();
        write();
    }

    /** The configuration as it is held right now. */
    static LayoutConfig current() {
        return config;
    }

    private static void write() {
        try {
            Files.createDirectories(path().getParent());
            Files.writeString(path(), config.toJson(), StandardCharsets.UTF_8);
        } catch (IOException | JsonParseException e) {
            problems = List.of("could not write " + FILE_NAME + ": " + e.getMessage());
        }
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }
}
