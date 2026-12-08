package io.github.eykettle.bentosort.family;

/** A member's registry identifier pattern, matched across two independent tokens. */
record MemberPattern(ItemId id) {

    static MemberPattern parse(String written) {
        ItemId id = ItemId.parse(written);
        if (!valid(id.namespace(), false) || id.namespace().equals("..")) {
            throw new IllegalArgumentException("invalid namespace");
        }
        if (!valid(id.path(), true)) {
            throw new IllegalArgumentException("invalid path");
        }
        return new MemberPattern(id);
    }

    private static boolean valid(String token, boolean path) {
        return token.chars().allMatch(c -> (c >= 'a' && c <= 'z')
                || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.'
                || c == '*' || c == '?' || (path && c == '/'));
    }

    boolean matches(ItemId value) {
        return matches(id.namespace(), value.namespace()) && matches(id.path(), value.path());
    }

    boolean matchesTag(String value) {
        int separator = value.indexOf(':');
        return separator > 0 && separator < value.length() - 1
                && matches(id.namespace(), value.substring(0, separator))
                && matches(id.path(), value.substring(separator + 1));
    }

    private static boolean matches(String pattern, String value) {
        int p = 0;
        int v = 0;
        int star = -1;
        int through = 0;
        while (v < value.length()) {
            if (p < pattern.length()) {
                char next = pattern.charAt(p);
                if (next == '*') {
                    star = p++;
                    through = v;
                    continue;
                }
                if (next == '?' || next == value.charAt(v)) {
                    p++;
                    v++;
                    continue;
                }
            }
            if (star < 0) {
                return false;
            }
            // Only the last star needs more room; it can absorb any unmatched prefix.
            p = star + 1;
            v = ++through;
        }
        while (p < pattern.length() && pattern.charAt(p) == '*') {
            p++;
        }
        return p == pattern.length();
    }
}
