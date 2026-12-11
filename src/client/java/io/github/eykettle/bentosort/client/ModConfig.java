package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.config.ConfigStore;
import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** The client's shared configuration store, read at start and on explicit reload. */
final class ModConfig {

    private static final String FILE_NAME = "bento-sort.json";
    private static final ConfigStore STORE = new ConfigStore(
            () -> FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME), Stacks::tagsOf);

    private ModConfig() {
    }

    static ConfigStore store() {
        return STORE;
    }

    static void usePages(ItemGroups source) {
        STORE.usePages(source);
    }

    static ItemGroups pages() {
        return STORE.pages();
    }

    static LayoutSettings settings() {
        return STORE.settings();
    }

    static ClickPace pace() {
        return STORE.current().pace();
    }

    static boolean guardBundles() {
        return STORE.current().guardBundles();
    }

    static List<String> problems() {
        return STORE.problems();
    }

    static List<String> load() {
        return STORE.load();
    }

    static ConfigStore.SaveResult replace(LayoutConfig next) {
        return STORE.replace(next);
    }

    static LayoutConfig current() {
        return STORE.current();
    }
}
