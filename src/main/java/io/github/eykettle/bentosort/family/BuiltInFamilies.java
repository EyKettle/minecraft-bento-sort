package io.github.eykettle.bentosort.family;

import java.util.List;
import java.util.stream.Stream;

final class BuiltInFamilies {

    private static final String NAMESPACE = "bento-sort:";

    static final List<FamilyMembership> MEMBERS = Stream.of(
            members("maps", "minecraft:map", "#minecraft:clonable_maps"),
            members("banners", "#minecraft:banners"),
            members("workstations", "minecraft:crafting_table", "minecraft:crafter",
                    "minecraft:stonecutter", "minecraft:loom", "minecraft:cartography_table",
                    "minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker",
                    "minecraft:brewing_stand", "minecraft:composter", "minecraft:cauldron",
                    "minecraft:smithing_table", "minecraft:grindstone", "minecraft:enchanting_table",
                    "#minecraft:anvil", "minecraft:fletching_table", "minecraft:lectern"),
            members("beds", "#minecraft:beds"),
            members("candles", "#minecraft:candles"),
            members("dyes", "#minecraft:dyes"),
            members("wool", "#minecraft:wool"),
            members("carpets", "#minecraft:wool_carpets"))
            .flatMap(stream -> stream).toList();

    private BuiltInFamilies() {
    }

    private static Stream<FamilyMembership> members(String name, String... selectors) {
        FamilyId family = FamilyId.of(NAMESPACE + name);
        return Stream.of(selectors).map(FamilyMember::parse)
                .map(member -> new FamilyMembership(member, family));
    }
}
