package io.github.eykettle.bentosort.config;

import com.google.gson.JsonParseException;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/** Owns one session's settings and the result of persisting them. */
public final class ConfigStore {

    @FunctionalInterface
    public interface Writer {
        void write(Path temporaryFile, String json) throws IOException;
    }

    public sealed interface SaveResult permits Saved, SessionOnly {
        List<String> problems();

        default boolean persisted() {
            return this == Saved.INSTANCE;
        }
    }

    public enum Saved implements SaveResult {
        INSTANCE;

        @Override
        public List<String> problems() {
            return List.of();
        }
    }

    public record SessionOnly(List<String> problems) implements SaveResult {
        public SessionOnly {
            problems = List.copyOf(problems);
            if (problems.isEmpty()) {
                throw new IllegalArgumentException("a session-only change needs a persistence reason");
            }
        }
    }

    private final Supplier<Path> file;
    private final TagIndex tags;
    private final Writer writer;
    private LayoutConfig config = LayoutConfig.defaults();
    private ItemGroups pages = ItemGroups.NONE;
    private LayoutSettings settings;
    private List<String> problems = List.of();

    public ConfigStore(Supplier<Path> file, TagIndex tags) {
        this(file, tags, (temporary, json) -> {
            Files.writeString(temporary, json, StandardCharsets.UTF_8);
        });
    }

    public ConfigStore(Supplier<Path> file, TagIndex tags, Writer writer) {
        this.file = Objects.requireNonNull(file, "configuration file source");
        this.tags = Objects.requireNonNull(tags, "tags");
        this.writer = Objects.requireNonNull(writer, "temporary-file writer");
        settings = config.toSettings(tags, pages);
    }

    public LayoutConfig current() {
        return config;
    }

    public LayoutSettings settings() {
        return settings;
    }

    public ItemGroups pages() {
        return pages;
    }

    public void usePages(ItemGroups source) {
        pages = Objects.requireNonNull(source, "category pages");
        settings = config.toSettings(tags, pages);
    }

    public List<String> problems() {
        return problems;
    }

    /** An unreadable existing file remains available for the player to repair. */
    public List<String> load() {
        Path path = configurationFile();
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            use(LayoutConfig.defaults());
            problems = write(config, path).problems();
            return problems;
        }
        try {
            LayoutConfig.Parsed parsed = LayoutConfig.parse(
                    Files.readString(path, StandardCharsets.UTF_8));
            use(parsed.config());
            problems = parsed.problems();
        } catch (IOException failure) {
            use(LayoutConfig.defaults());
            problems = List.of("could not read " + path.getFileName() + ": " + failure.getMessage());
        }
        return problems;
    }

    /** The session changes even when persisting it fails. */
    public SaveResult replace(LayoutConfig next) {
        use(next);
        SaveResult result = write(config, configurationFile());
        problems = result.problems();
        return result;
    }

    private void use(LayoutConfig next) {
        Objects.requireNonNull(next, "configuration");
        LayoutSettings derived = next.toSettings(tags, pages);
        config = next;
        settings = derived;
    }

    private Path configurationFile() {
        Path path = Objects.requireNonNull(file.get(), "configuration file");
        if (path.getFileName() == null) {
            throw new IllegalArgumentException("the configuration path must name a file");
        }
        return path;
    }

    private SaveResult write(LayoutConfig next, Path writtenPath) {
        Path temporary = null;
        try {
            String json = next.toJson();
            Path target = writtenPath.toAbsolutePath().normalize();
            if (!Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) {
                target = target.toRealPath();
            }
            Files.createDirectories(target.getParent());
            temporary = Files.createTempFile(target.getParent(),
                    target.getFileName() + ".", ".tmp");
            writer.write(temporary, json);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            return Saved.INSTANCE;
        } catch (IOException | JsonParseException failure) {
            List<String> errors = new ArrayList<>();
            errors.add("could not write " + writtenPath.getFileName() + ": " + failure.getMessage());
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException cleanup) {
                    errors.add("could not remove temporary file " + temporary.getFileName()
                            + ": " + cleanup.getMessage());
                }
            }
            return new SessionOnly(errors);
        }
    }
}
