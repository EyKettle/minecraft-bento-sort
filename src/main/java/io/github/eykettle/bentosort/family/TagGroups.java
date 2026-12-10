package io.github.eykettle.bentosort.family;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** The stable suffix selected by the first matching configured tag prefix. */
public final class TagGroups {

    private TagGroups() {
    }

    public static Optional<String> firstGroup(Set<String> tags, List<String> prefixes) {
        for (String prefix : prefixes) {
            Optional<String> first = tags.stream()
                    .filter(tag -> tag.startsWith(prefix) && tag.length() > prefix.length())
                    .min(String::compareTo);
            if (first.isPresent()) {
                return first.map(tag -> tag.substring(prefix.length()));
            }
        }
        return Optional.empty();
    }
}
