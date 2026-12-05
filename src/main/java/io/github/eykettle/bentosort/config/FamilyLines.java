package io.github.eykettle.bentosort.config;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.ItemId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A family table written one family per line, for the settings screen to edit.
 *
 * <p>The file keeps a family as an object with a list inside it, and Cloth Config has
 * no entry that adds or removes an object. A line holds what a family is, so the
 * screen's own add and remove buttons become the two operations a family table needs,
 * and the line order is the order families sit in the container — the same reading the
 * file gives.
 *
 * <pre>{@code
 * iron = #c:ingots/iron, minecraft:iron_ingot, minecraft:iron_block
 * }</pre>
 *
 * <p>The separator is {@code =} rather than {@code :} because both an id and a member
 * contain colons, and only the first colon would be the id's.
 */
public final class FamilyLines {

    private static final String SEPARATOR = "=";
    private static final String MEMBER_SEPARATOR = ",";
    private static final String TAG_MARK = "#";

    private FamilyLines() {
    }

    /** One family as a line, in the notation {@link #read} reads back. */
    public static String write(LayoutConfig.FamilyEntry family) {
        List<String> members = new ArrayList<>();
        family.tagMembers().forEach(tag -> members.add(TAG_MARK + tag));
        for (ItemId item : family.itemMembers()) {
            members.add(item.toString());
        }
        if (members.isEmpty()) {
            return family.id().value();
        }
        return family.id().value() + " " + SEPARATOR + " " + String.join(MEMBER_SEPARATOR + " ", members);
    }

    /** Every family as lines, in the order they were given. */
    public static List<String> writeAll(List<LayoutConfig.FamilyEntry> families) {
        List<String> lines = new ArrayList<>(families.size());
        for (LayoutConfig.FamilyEntry family : families) {
            lines.add(write(family));
        }
        return List.copyOf(lines);
    }

    /**
     * What the settings screen should say about one line beside it, or empty when the
     * line can be read.
     *
     * <p>A blank line is not a problem: the screen's add button produces one, and a
     * player who leaves it blank is saying nothing rather than saying something wrong.
     * The message is short because it sits in a tooltip next to the line. It reports
     * the first thing wrong rather than all of them, because a cell shows one tooltip.
     */
    public static Optional<String> problemWith(String line) {
        if (line == null || line.isBlank()) {
            return Optional.empty();
        }
        int separator = line.indexOf(SEPARATOR);
        String id = (separator < 0 ? line : line.substring(0, separator)).trim();
        if (id.isEmpty()) {
            return Optional.of("a family id is needed before " + SEPARATOR);
        }
        if (separator < 0) {
            return Optional.empty();
        }
        for (String member : membersOf(line.substring(separator + SEPARATOR.length()))) {
            Optional<String> problem = LayoutConfig.problemWithMember(member);
            if (problem.isPresent()) {
                return Optional.of(problem.get().replace("it ", "\"" + member + "\" "));
            }
        }
        return Optional.empty();
    }

    /**
     * The families the lines name, in line order.
     *
     * <p>A line without an id cannot name a family and is left out; a line whose id is
     * readable keeps the family even when one member is not, because a family that
     * holds three of the four items a player meant still places those three where they
     * expect. The same rule the file follows, so a table written either way reads alike.
     * A blank line is skipped without comment, and an id listed twice keeps its first
     * line, because the second would claim the region order the first already took.
     */
    public static List<LayoutConfig.FamilyEntry> read(List<String> lines, List<String> problems) {
        List<LayoutConfig.FamilyEntry> families = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int position = 0;
        for (String line : lines) {
            position++;
            if (line == null || line.isBlank()) {
                continue;
            }
            int separator = line.indexOf(SEPARATOR);
            String id = (separator < 0 ? line : line.substring(0, separator)).trim();
            if (id.isEmpty()) {
                problems.add("family line " + position + " has no id before " + SEPARATOR
                        + ", skipping it");
                continue;
            }
            if (!seen.add(id)) {
                problems.add("family \"" + id + "\" is listed twice, keeping the first");
                continue;
            }
            List<String> members = new ArrayList<>();
            for (String member : separator < 0
                    ? List.<String>of()
                    : membersOf(line.substring(separator + SEPARATOR.length()))) {
                Optional<String> problem = LayoutConfig.problemWithMember(member);
                if (problem.isPresent()) {
                    problems.add("family \"" + id + "\" has a member that names nothing ("
                            + problem.get() + "), skipping it");
                    continue;
                }
                members.add(member);
            }
            families.add(LayoutConfig.FamilyEntry.of(FamilyId.of(id), members));
        }
        return List.copyOf(families);
    }

    /** The members of one line, with the blanks a trailing comma leaves behind removed. */
    private static List<String> membersOf(String written) {
        List<String> members = new ArrayList<>();
        for (String part : written.split(MEMBER_SEPARATOR, -1)) {
            String member = part.trim();
            if (!member.isEmpty()) {
                members.add(member);
            }
        }
        return members;
    }
}
