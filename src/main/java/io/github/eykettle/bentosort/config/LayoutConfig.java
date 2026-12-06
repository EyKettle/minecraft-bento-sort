package io.github.eykettle.bentosort.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMembership;
import io.github.eykettle.bentosort.family.FamilyResolver;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.TagFamilyResolver;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import io.github.eykettle.bentosort.plan.FamilyOrder;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The player's layout configuration, as it is written down.
 *
 * <p>Everything a player can change about a layout lives in one JSON object: which
 * families exist and in what order they sit, which tags and items belong to each,
 * how the container's width is cut, and how tightly a container with room to spare
 * is packed. It is one file because those answers depend on each other — a family is
 * only worth naming if it is also placed in order, and a tag prefix means nothing
 * unless tag resolution is switched on.
 *
 * <p>Parsing never throws on a bad file. A configuration is hand-written, so a
 * typo is expected rather than exceptional, and the useful answer is a list of
 * what could not be read alongside settings that still work. A player who
 * mistypes one family keeps the rest of their arrangement instead of losing all
 * of it.
 */
public record LayoutConfig(
        RegionWidthPolicy widthPolicy,
        ClickPace pace,
        CompactMode compact,
        boolean sortOnOpen,
        DepositMode depositMode,
        boolean sortUnknownMenus,
        boolean guardBundles,
        boolean resolveByTag,
        boolean resolveByTable,
        boolean resolveByName,
        List<String> tagPrefixes,
        List<FamilyEntry> families) {

    private static final String KEY_WIDTH_POLICY = "widthPolicy";
    private static final String KEY_PACE = "pace";
    private static final String KEY_COMPACT = "compact";
    private static final String KEY_SORT_ON_OPEN = "sortOnOpen";
    private static final String KEY_DEPOSIT_MODE = "depositMode";
    private static final String KEY_SORT_UNKNOWN = "sortUnknownMenus";
    private static final String KEY_GUARD_BUNDLES = "guardBundles";
    private static final String KEY_RESOLVERS = "resolvers";
    private static final String KEY_TAG_PREFIXES = "tagPrefixes";
    private static final String KEY_FAMILIES = "families";
    private static final String KEY_FAMILY_ID = "id";
    private static final String KEY_MEMBERS = "members";

    /** A member written as a tag is prefixed with {@code #}, as item tags are written everywhere else. */
    private static final String TAG_MARK = "#";

    /** One resolver name, as it appears in the file. */
    private static final String TAG = "tag";
    private static final String TABLE = "table";
    private static final String NAME = "name";

    public LayoutConfig {
        if (widthPolicy == null) {
            throw new IllegalArgumentException("widthPolicy may not be null");
        }
        if (pace == null) {
            throw new IllegalArgumentException("pace may not be null");
        }
        if (compact == null) {
            throw new IllegalArgumentException("compact may not be null");
        }
        tagPrefixes = List.copyOf(tagPrefixes);
        families = List.copyOf(families);
    }

    /** The configuration a fresh install reads: names by registry name, greedy width. */
    public static LayoutConfig defaults() {
        return new LayoutConfig(
                RegionWidthPolicy.GREEDY, ClickPace.INSTANT, CompactMode.AUTO, false,
                DepositMode.OFF, true, true, false, false, true, List.of(), List.of());
    }

    /**
     * One family and the items and tags it claims.
     *
     * <p>A family's position in the configuration's list is its position in the
     * container, so the list is an order as well as a membership table. A tag
     * member claims every item carrying that tag; an item member claims one item.
     *
     * <p>The members keep the order they were written in, tags and items interleaved.
     * That order is the record's fourth component because nothing else can carry it:
     * splitting the members into a tag list and an item list keeps each list's order
     * and loses the order between them, and a round trip through the settings screen
     * would then hand the player back a line they did not write.
     */
    public record FamilyEntry(FamilyId id, List<String> tagMembers, List<ItemId> itemMembers,
            List<String> writtenOrder) {

        public FamilyEntry {
            if (id == null) {
                throw new IllegalArgumentException("a family needs an id");
            }
            tagMembers = List.copyOf(tagMembers);
            itemMembers = List.copyOf(itemMembers);
            writtenOrder = List.copyOf(writtenOrder);
        }

        /**
         * A family whose members are given as the tags and items a caller holds apart.
         *
         * <p>The interleaved order is rebuilt as every tag followed by every item,
         * which is the best this constructor can know: the caller kept them in two
         * lists, so the order between the two was never recorded. A caller that knows
         * the order a player wrote uses {@link #of}.
         */
        public FamilyEntry(FamilyId id, List<String> tagMembers, List<ItemId> itemMembers) {
            this(id, tagMembers, itemMembers, interleave(tagMembers, itemMembers));
        }

        private static List<String> interleave(List<String> tagMembers,
                List<ItemId> itemMembers) {
            List<String> members = new ArrayList<>(tagMembers.size() + itemMembers.size());
            tagMembers.forEach(tag -> members.add(TAG_MARK + tag));
            itemMembers.forEach(item -> members.add(item.toString()));
            return members;
        }

        /** The members in the order they were written, tags and items interleaved. */
        public static FamilyEntry of(FamilyId id, List<String> members) {
            List<String> tags = new ArrayList<>(members.size());
            List<ItemId> items = new ArrayList<>(members.size());
            List<String> order = new ArrayList<>(members.size());
            for (String member : members) {
                if (member == null || member.isBlank()) {
                    continue;
                }
                if (member.startsWith(TAG_MARK)) {
                    String tag = member.substring(TAG_MARK.length());
                    tags.add(tag);
                    order.add(TAG_MARK + tag);
                } else {
                    ItemId item = ItemId.parse(member);
                    items.add(item);
                    order.add(item.toString());
                }
            }
            return new FamilyEntry(id, tags, items, order);
        }
    }

    /**
     * What reading a file produced.
     *
     * @param config   the settings the file describes, with unreadable parts dropped
     * @param problems what could not be read, in the order it was found
     */
    public record Parsed(LayoutConfig config, List<String> problems) {

        public Parsed {
            if (config == null) {
                throw new IllegalArgumentException("config may not be null");
            }
            problems = List.copyOf(problems);
        }

        public boolean isClean() {
            return problems.isEmpty();
        }
    }

    /**
     * Reads a configuration, keeping whatever it can.
     *
     * <p>A field that is missing keeps its default. A field whose value cannot be
     * read is reported and also keeps its default, because a half-read setting is
     * worse than the documented one.
     */
    public static Parsed parse(String json) {
        List<String> problems = new ArrayList<>();
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) {
                problems.add("the file is not a JSON object");
                return new Parsed(defaults(), problems);
            }
            root = parsed.getAsJsonObject();
        } catch (JsonSyntaxException e) {
            problems.add("the file is not valid JSON: " + e.getMessage());
            return new Parsed(defaults(), problems);
        }

        LayoutConfig fallback = defaults();
        RegionWidthPolicy widthPolicy = readWidthPolicy(root, fallback.widthPolicy(), problems);
        ClickPace pace = readPace(root, fallback.pace(), problems);
        CompactMode compact = readCompact(root, fallback.compact(), problems);
        boolean sortOnOpen = readBoolean(root, KEY_SORT_ON_OPEN, fallback.sortOnOpen(), problems);
        DepositMode depositMode = readDepositMode(root, fallback.depositMode(), problems);
        boolean sortUnknownMenus =
                readBoolean(root, KEY_SORT_UNKNOWN, fallback.sortUnknownMenus(), problems);
        boolean guardBundles =
                readBoolean(root, KEY_GUARD_BUNDLES, fallback.guardBundles(), problems);

        boolean byTag = fallback.resolveByTag();
        boolean byTable = fallback.resolveByTable();
        boolean byName = fallback.resolveByName();
        if (root.has(KEY_RESOLVERS)) {
            List<String> kinds = readStringList(root.get(KEY_RESOLVERS), KEY_RESOLVERS, problems);
            byTag = kinds.contains(TAG);
            byTable = kinds.contains(TABLE);
            byName = kinds.contains(NAME);
            for (String kind : kinds) {
                if (!kind.equals(TAG) && !kind.equals(TABLE) && !kind.equals(NAME)) {
                    problems.add("unknown resolver \"" + kind + "\"; the known ones are "
                            + TAG + ", " + TABLE + ", " + NAME);
                }
            }
            if (!byTag && !byTable && !byName) {
                problems.add("no resolver is switched on, so no item can be named; "
                        + "falling back to " + NAME);
                byName = true;
            }
        }

        List<String> tagPrefixes = root.has(KEY_TAG_PREFIXES)
                ? readTagPrefixes(root.get(KEY_TAG_PREFIXES), problems)
                : fallback.tagPrefixes();
        if (byTag && tagPrefixes.isEmpty()) {
            problems.add("tag resolution is on but no tag prefix is listed, so it cannot "
                    + "claim anything; tag resolution is off until a prefix is added");
            byTag = false;
        }

        List<FamilyEntry> families = root.has(KEY_FAMILIES)
                ? readFamilies(root.get(KEY_FAMILIES), problems)
                : fallback.families();

        return new Parsed(
                new LayoutConfig(widthPolicy, pace, compact, sortOnOpen, depositMode,
                        sortUnknownMenus, guardBundles, byTag, byTable, byName, tagPrefixes,
                        families),
                problems);
    }

    private static RegionWidthPolicy readWidthPolicy(JsonObject root,
            RegionWidthPolicy fallback, List<String> problems) {
        if (!root.has(KEY_WIDTH_POLICY)) {
            return fallback;
        }
        JsonElement value = root.get(KEY_WIDTH_POLICY);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            problems.add("\"" + KEY_WIDTH_POLICY + "\" must be a name, keeping " + fallback);
            return fallback;
        }
        String name = value.getAsString().toUpperCase(Locale.ROOT);
        for (RegionWidthPolicy policy : RegionWidthPolicy.values()) {
            if (policy.name().equals(name)) {
                return policy;
            }
        }
        problems.add("unknown width policy \"" + value.getAsString() + "\", keeping " + fallback);
        return fallback;
    }

    private static ClickPace readPace(JsonObject root, ClickPace fallback, List<String> problems) {
        if (!root.has(KEY_PACE)) {
            return fallback;
        }
        JsonElement value = root.get(KEY_PACE);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            problems.add("\"" + KEY_PACE + "\" must be a name, keeping " + fallback);
            return fallback;
        }
        String name = value.getAsString().toUpperCase(Locale.ROOT);
        for (ClickPace pace : ClickPace.values()) {
            if (pace.name().equals(name)) {
                return pace;
            }
        }
        problems.add("unknown pace \"" + value.getAsString() + "\", keeping " + fallback);
        return fallback;
    }

    private static DepositMode readDepositMode(JsonObject root, DepositMode fallback,
            List<String> problems) {
        if (!root.has(KEY_DEPOSIT_MODE)) {
            return fallback;
        }
        JsonElement value = root.get(KEY_DEPOSIT_MODE);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            problems.add("\"" + KEY_DEPOSIT_MODE + "\" must be a name, keeping " + fallback);
            return fallback;
        }
        String name = value.getAsString().toUpperCase(Locale.ROOT);
        for (DepositMode mode : DepositMode.values()) {
            if (mode.name().equals(name)) {
                return mode;
            }
        }
        problems.add("unknown deposit mode \"" + value.getAsString() + "\", keeping " + fallback);
        return fallback;
    }

    private static CompactMode readCompact(JsonObject root, CompactMode fallback,
            List<String> problems) {
        if (!root.has(KEY_COMPACT)) {
            return fallback;
        }
        JsonElement value = root.get(KEY_COMPACT);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            problems.add("\"" + KEY_COMPACT + "\" must be a name, keeping " + fallback);
            return fallback;
        }
        String name = value.getAsString().toUpperCase(Locale.ROOT);
        for (CompactMode mode : CompactMode.values()) {
            if (mode.name().equals(name)) {
                return mode;
            }
        }
        problems.add("unknown compact mode \"" + value.getAsString() + "\", keeping " + fallback);
        return fallback;
    }

    private static boolean readBoolean(JsonObject root, String key, boolean fallback,
            List<String> problems) {
        if (!root.has(key)) {
            return fallback;
        }
        JsonElement value = root.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            problems.add("\"" + key + "\" must be true or false, keeping " + fallback);
            return fallback;
        }
        return value.getAsBoolean();
    }

    private static List<String> readStringList(JsonElement element, String key,
            List<String> problems) {
        if (!element.isJsonArray()) {
            problems.add("\"" + key + "\" must be a list");
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
                values.add(entry.getAsString());
            } else {
                problems.add("every entry of \"" + key + "\" must be text, skipping one");
            }
        }
        return List.copyOf(values);
    }

    /**
     * The tag prefixes that can actually name something.
     *
     * <p>A blank prefix would match every tag and claim the whole tag as a family
     * name, which is never what a player wrote, so it is reported and dropped.
     */
    private static List<String> readTagPrefixes(JsonElement element, List<String> problems) {
        List<String> written = readStringList(element, KEY_TAG_PREFIXES, problems);
        List<String> usable = new ArrayList<>(written.size());
        for (String prefix : written) {
            if (prefix.isBlank()) {
                problems.add("a tag prefix is blank, so every tag would match it; skipping it");
                continue;
            }
            usable.add(prefix);
        }
        return List.copyOf(usable);
    }

    /**
     * Why a member cannot join a family, or empty when it can.
     *
     * <p>The check exists because a member is parsed into an {@link ItemId} or a tag
     * name, and both reject a blank: an empty entry in the file is a leftover comma,
     * which the reader would otherwise have to crash on or swallow silently.
     */
    public static Optional<String> problemWithMember(String member) {
        if (member == null || member.isBlank()) {
            return Optional.of("it is blank");
        }
        if (member.startsWith(TAG_MARK)) {
            String tag = member.substring(TAG_MARK.length());
            return tag.isBlank()
                    ? Optional.of("it says \"#\" without a tag name")
                    : Optional.empty();
        }
        try {
            ItemId.parse(member);
        } catch (IllegalArgumentException e) {
            return Optional.of("it does not name an item: " + e.getMessage());
        }
        return Optional.empty();
    }

    private static List<FamilyEntry> readFamilies(JsonElement element, List<String> problems) {
        if (!element.isJsonArray()) {
            problems.add("\"" + KEY_FAMILIES + "\" must be a list");
            return List.of();
        }
        List<FamilyEntry> families = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int position = 0;
        for (JsonElement entry : element.getAsJsonArray()) {
            position++;
            if (!entry.isJsonObject()) {
                problems.add("family " + position + " is not an object, skipping it");
                continue;
            }
            JsonObject family = entry.getAsJsonObject();
            if (!family.has(KEY_FAMILY_ID) || !family.get(KEY_FAMILY_ID).isJsonPrimitive()) {
                problems.add("family " + position + " has no \"" + KEY_FAMILY_ID
                        + "\", skipping it");
                continue;
            }
            String id = family.get(KEY_FAMILY_ID).getAsString();
            if (id.isBlank()) {
                problems.add("family " + position + " has a blank id, skipping it");
                continue;
            }
            if (!seen.add(id)) {
                problems.add("family \"" + id + "\" is listed twice, keeping the first");
                continue;
            }
            List<String> members = family.has(KEY_MEMBERS)
                    ? readMembers(family.get(KEY_MEMBERS), id, problems)
                    : List.of();
            families.add(FamilyEntry.of(FamilyId.of(id), members));
        }
        return List.copyOf(families);
    }

    private static List<String> readMembers(JsonElement element, String familyId,
            List<String> problems) {
        List<String> written = readStringList(element, KEY_MEMBERS, problems);
        List<String> usable = new ArrayList<>(written.size());
        Set<String> seen = new LinkedHashSet<>();
        for (String member : written) {
            Optional<String> problem = problemWithMember(member);
            if (problem.isPresent()) {
                problems.add("family \"" + familyId + "\" has a member that names nothing ("
                        + problem.get() + "), skipping it");
                continue;
            }
            if (!seen.add(member)) {
                problems.add("family \"" + familyId + "\" lists \"" + member
                        + "\" twice, keeping the first");
                continue;
            }
            usable.add(member);
        }
        return List.copyOf(usable);
    }

    /**
     * The layout settings this configuration describes.
     *
     * @param tags   what tags each item carries, which only the game can answer
     * @param groups which of the game's category pages each item is on, likewise
     */
    public LayoutSettings toSettings(TagIndex tags, ItemGroups groups) {
        List<FamilyResolver> chain = new ArrayList<>(3);
        if (resolveByTag) {
            chain.add(new TagFamilyResolver(tags, tagPrefixes));
        }
        if (resolveByTable) {
            chain.add(FamilyResolver.table(memberships()));
        }
        if (resolveByName) {
            chain.add(FamilyResolver.byName());
        }
        if (chain.isEmpty()) {
            chain.add(FamilyResolver.byName());
        }
        return new LayoutSettings(
                new FamilyResolverChain(chain),
                order(),
                tags,
                compressedTagPrefixes(),
                widthPolicy,
                compact,
                groups,
                sortOnOpen,
                depositMode,
                sortUnknownMenus);
    }

    private List<FamilyMembership> memberships() {
        List<FamilyMembership> memberships = new ArrayList<>();
        for (FamilyEntry family : families) {
            for (ItemId item : family.itemMembers()) {
                memberships.add(new FamilyMembership(item, family.id()));
            }
        }
        return memberships;
    }

    /**
     * The order families sit in.
     *
     * <p>A tag member claims many items without naming them, and the layout cannot
     * ask which family an item belongs to without going through the resolver. The
     * order only needs the family ids, so it is read straight off the list.
     */
    public FamilyOrder order() {
        List<FamilyId> ids = new ArrayList<>(families.size());
        for (FamilyEntry family : families) {
            ids.add(family.id());
        }
        return new FamilyOrder(ids);
    }

    /**
     * The tag prefixes a tag carries that may compress two items together.
     *
     * <p>The same prefixes that name a family also say what two items of one family
     * look like, so a player writes them once.
     */
    private List<String> compressedTagPrefixes() {
        return resolveByTag ? tagPrefixes : List.of();
    }

    /** The configuration as it is written to disk. */
    public String toJson() {
        JsonObject root = new JsonObject();
        root.addProperty(KEY_WIDTH_POLICY, widthPolicy.name());
        root.addProperty(KEY_PACE, pace.name());
        root.addProperty(KEY_COMPACT, compact.name());
        root.addProperty(KEY_SORT_ON_OPEN, sortOnOpen);
        root.addProperty(KEY_DEPOSIT_MODE, depositMode.name());
        root.addProperty(KEY_SORT_UNKNOWN, sortUnknownMenus);
        root.addProperty(KEY_GUARD_BUNDLES, guardBundles);
        JsonArray resolvers = new JsonArray();
        if (resolveByTag) {
            resolvers.add(TAG);
        }
        if (resolveByTable) {
            resolvers.add(TABLE);
        }
        if (resolveByName) {
            resolvers.add(NAME);
        }
        root.add(KEY_RESOLVERS, resolvers);
        JsonArray prefixes = new JsonArray();
        tagPrefixes.forEach(prefixes::add);
        root.add(KEY_TAG_PREFIXES, prefixes);
        JsonArray familyArray = new JsonArray();
        for (FamilyEntry family : families) {
            JsonObject entry = new JsonObject();
            entry.addProperty(KEY_FAMILY_ID, family.id().value());
            JsonArray members = new JsonArray();
            family.writtenOrder().forEach(members::add);
            entry.add(KEY_MEMBERS, members);
            familyArray.add(entry);
        }
        root.add(KEY_FAMILIES, familyArray);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    /** The family a table member names, if any, which a command reports back. */
    public Optional<FamilyId> familyOf(ItemId item) {
        for (FamilyEntry family : families) {
            if (family.itemMembers().contains(item)) {
                return Optional.of(family.id());
            }
        }
        return Optional.empty();
    }

    /**
     * The same configuration with one setting changed.
     *
     * <p>A command changes one field and has to say what the other eight are. Naming
     * them at every call site is how a command that forgets to carry one setting
     * silently resets it, so each change goes through one place that carries them all.
     */
    /** This configuration with the width policy replaced, every other answer kept. */
    public LayoutConfig withWidthPolicy(RegionWidthPolicy policy) {
        return new LayoutConfig(policy, pace, compact, sortOnOpen, depositMode, sortUnknownMenus,
                guardBundles, resolveByTag, resolveByTable, resolveByName, tagPrefixes, families);
    }

    /** This configuration with the click pace replaced, every other answer kept. */
    public LayoutConfig withPace(ClickPace next) {
        return new LayoutConfig(widthPolicy, next, compact, sortOnOpen, depositMode,
                sortUnknownMenus, guardBundles, resolveByTag, resolveByTable, resolveByName,
                tagPrefixes, families);
    }

    /** This configuration with the compactness replaced, every other answer kept. */
    public LayoutConfig withCompact(CompactMode next) {
        return new LayoutConfig(widthPolicy, pace, next, sortOnOpen, depositMode, sortUnknownMenus,
                guardBundles, resolveByTag, resolveByTable, resolveByName, tagPrefixes, families);
    }

    /** This configuration with sort-on-open replaced, every other answer kept. */
    public LayoutConfig withSortOnOpen(boolean on) {
        return new LayoutConfig(widthPolicy, pace, compact, on, depositMode, sortUnknownMenus,
                guardBundles, resolveByTag, resolveByTable, resolveByName, tagPrefixes, families);
    }

    /** This configuration with the deposit mode replaced, every other answer kept. */
    public LayoutConfig withDepositMode(DepositMode mode) {
        return new LayoutConfig(widthPolicy, pace, compact, sortOnOpen, mode, sortUnknownMenus,
                guardBundles, resolveByTag, resolveByTable, resolveByName, tagPrefixes, families);
    }

    /** This configuration with the unknown-menu switch replaced, every other answer kept. */
    public LayoutConfig withSortUnknownMenus(boolean on) {
        return new LayoutConfig(widthPolicy, pace, compact, sortOnOpen, depositMode, on,
                guardBundles, resolveByTag, resolveByTable, resolveByName, tagPrefixes, families);
    }

    /** This configuration with the container-item guard replaced, every other answer kept. */
    public LayoutConfig withGuardBundles(boolean on) {
        return new LayoutConfig(widthPolicy, pace, compact, sortOnOpen, depositMode,
                sortUnknownMenus, on, resolveByTag, resolveByTable, resolveByName, tagPrefixes,
                families);
    }

    /** This configuration with the family list replaced, every other answer kept. */
    public LayoutConfig withFamilies(List<FamilyEntry> next) {
        return new LayoutConfig(widthPolicy, pace, compact, sortOnOpen, depositMode,
                sortUnknownMenus, guardBundles, resolveByTag, resolveByTable, resolveByName,
                tagPrefixes, next);
    }
}
