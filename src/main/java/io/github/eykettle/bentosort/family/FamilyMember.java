package io.github.eykettle.bentosort.family;

import java.util.Set;

/** One written selector for a registry item or one of the item's tags. */
public final class FamilyMember {

    private static final String TAG_MARK = "#";

    private final String written;
    private final MemberPattern pattern;
    private final boolean tag;

    private FamilyMember(String written, MemberPattern pattern, boolean tag) {
        this.written = written;
        this.pattern = pattern;
        this.tag = tag;
    }

    public static FamilyMember parse(String written) {
        if (written == null || written.isBlank()) {
            throw new IllegalArgumentException("it is blank");
        }
        boolean tag = written.startsWith(TAG_MARK);
        String identifier = tag ? written.substring(TAG_MARK.length()) : written;
        return new FamilyMember(written, MemberPattern.parse(identifier), tag);
    }

    public String written() {
        return written;
    }

    /** Spelling-independent identity for recognizing a repeated member. */
    public String selectorKey() {
        return (tag ? TAG_MARK : "") + pattern.id();
    }

    boolean isTag() {
        return tag;
    }

    boolean matches(ItemId item, Set<String> itemTags) {
        return tag ? itemTags.stream().anyMatch(pattern::matchesTag) : pattern.matches(item);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FamilyMember member && written.equals(member.written);
    }

    @Override
    public int hashCode() {
        return written.hashCode();
    }
}
