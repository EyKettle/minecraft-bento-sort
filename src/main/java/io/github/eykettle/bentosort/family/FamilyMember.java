package io.github.eykettle.bentosort.family;

import java.util.Set;

/** One written selector for a registry item or one of the item's tags. */
public final class FamilyMember {

    private static final String TAG_MARK = "#";

    private final String written;
    private final ItemId id;
    private final boolean tag;

    private FamilyMember(String written, ItemId id, boolean tag) {
        this.written = written;
        this.id = id;
        this.tag = tag;
    }

    public static FamilyMember parse(String written) {
        if (written == null || written.isBlank()) {
            throw new IllegalArgumentException("it is blank");
        }
        boolean tag = written.startsWith(TAG_MARK);
        String identifier = tag ? written.substring(TAG_MARK.length()) : written;
        return new FamilyMember(written, ItemId.parse(identifier), tag);
    }

    public String written() {
        return written;
    }

    /** Spelling-independent identity for recognizing a repeated member. */
    public String selectorKey() {
        return (tag ? TAG_MARK : "") + id;
    }

    boolean isTag() {
        return tag;
    }

    boolean matches(ItemId item, Set<String> itemTags) {
        return tag ? itemTags.contains(id.toString()) : id.equals(item);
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
