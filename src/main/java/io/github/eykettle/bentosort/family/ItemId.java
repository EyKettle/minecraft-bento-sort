package io.github.eykettle.bentosort.family;

/**
 * A registry name such as {@code minecraft:iron_ingot}, split into the namespace
 * that owns it and the path that names it.
 */
public record ItemId(String namespace, String path) {

    public ItemId {
        requireToken(namespace, "namespace");
        requireToken(path, "path");
    }

    public static ItemId parse(String registryName) {
        int separator = registryName.indexOf(':');
        if (separator < 0) {
            return new ItemId("minecraft", registryName);
        }
        return new ItemId(registryName.substring(0, separator),
                registryName.substring(separator + 1));
    }

    /**
     * The family a name alone suggests: the word that names the material, which
     * is the first word of the path in the {@code material_form} naming every
     * vanilla item follows ({@code iron_ingot}, {@code iron_block}).
     */
    public String nameDerivedFamily() {
        int separator = path.indexOf('_');
        String material = separator < 0 ? path : path.substring(0, separator);
        return namespace + ":" + material;
    }

    @Override
    public String toString() {
        return namespace + ":" + path;
    }

    private static void requireToken(String value, String what) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(what + " must not be blank");
        }
        if (value.indexOf(':') >= 0 && what.equals("path")) {
            throw new IllegalArgumentException("path must not contain ':', was " + value);
        }
    }
}
