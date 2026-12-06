package io.github.eykettle.bentosort.client;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.plan.CompactMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/**
 * The commands that change a layout configuration.
 *
 * <p>A family list is a table, and a table does not fit on a screen built out of
 * sliders. So the two kinds of setting are changed by two means: a value that is one
 * of a few choices belongs on a config screen, and a list of families belongs in a
 * command that names one family at a time and in order.
 *
 * <p>Every command reports what it changed. A player who adds a family and reads
 * nothing back cannot tell whether they typed the id the game agreed with, and the
 * next thing they do is open the JSON to check.
 */
final class Commands {

    private Commands() {
    }

    static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
                dispatcher.register(ClientCommands.literal("bentosort")
                        .then(ClientCommands.literal("width")
                                .then(ClientCommands.argument("policy", StringArgumentType.word())
                                        .executes(ctx -> setWidth(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "policy")))))
                        .then(ClientCommands.literal("pace")
                                .then(ClientCommands.argument("pace", StringArgumentType.word())
                                        .executes(ctx -> setPace(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "pace")))))
                        .then(ClientCommands.literal("compact")
                                .then(ClientCommands.argument("mode", StringArgumentType.word())
                                        .executes(ctx -> setCompact(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "mode")))))
                        .then(ClientCommands.literal("sort-on-open")
                                .then(ClientCommands.argument("on", BoolArgumentType.bool())
                                        .executes(ctx -> setSortOnOpen(ctx.getSource(),
                                                BoolArgumentType.getBool(ctx, "on")))))
                        .then(ClientCommands.literal("deposit-mode")
                                .then(ClientCommands.argument("mode", StringArgumentType.word())
                                        .executes(ctx -> setDepositMode(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "mode")))))
                        .then(ClientCommands.literal("sort-unknown")
                                .then(ClientCommands.argument("on", BoolArgumentType.bool())
                                        .executes(ctx -> setSortUnknown(ctx.getSource(),
                                                BoolArgumentType.getBool(ctx, "on")))))
                        .then(ClientCommands.literal("guard-bundles")
                                .then(ClientCommands.argument("on", BoolArgumentType.bool())
                                        .executes(ctx -> setGuardBundles(ctx.getSource(),
                                                BoolArgumentType.getBool(ctx, "on")))))
                        .then(ClientCommands.literal("family")
                                .then(ClientCommands.literal("list")
                                        .executes(ctx -> listFamilies(ctx.getSource())))
                                .then(ClientCommands.literal("add")
                                        .then(ClientCommands.argument("id", StringArgumentType.word())
                                                .executes(ctx -> addFamily(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "id")))))
                                .then(ClientCommands.literal("remove")
                                        .then(ClientCommands.argument("id", StringArgumentType.word())
                                                .executes(ctx -> removeFamily(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "id")))))
                                .then(ClientCommands.literal("member")
                                        .then(ClientCommands.argument("id",
                                                        StringArgumentType.word())
                                                .then(ClientCommands.argument("member",
                                                                StringArgumentType.greedyString())
                                                        .executes(ctx -> addMember(ctx.getSource(),
                                                                StringArgumentType.getString(
                                                                        ctx, "id"),
                                                                StringArgumentType.getString(
                                                                        ctx, "member")))))))
                        .then(ClientCommands.literal("reload")
                                .executes(ctx -> reload(ctx.getSource())))
                        .then(ClientCommands.literal("config")
                                .executes(ctx -> openConfig(ctx.getSource())))));
    }

    private static int setWidth(FabricClientCommandSource source, String written) {
        RegionWidthPolicy policy;
        try {
            policy = RegionWidthPolicy.valueOf(written.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendError(Component.translatable("bento-sort.command.unknown-policy", written,
                    RegionWidthPolicy.GREEDY + ", " + RegionWidthPolicy.EVEN));
            return 0;
        }
        ModConfig.replace(ModConfig.current().withWidthPolicy(policy));
        source.sendFeedback(Component.translatable("bento-sort.command.width-set", policy.name()));
        return 1;
    }

    private static int setPace(FabricClientCommandSource source, String written) {
        ClickPace pace;
        try {
            pace = ClickPace.valueOf(written.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendError(Component.translatable("bento-sort.command.unknown-pace", written,
                    ClickPace.INSTANT + ", " + ClickPace.PACED));
            return 0;
        }
        ModConfig.replace(ModConfig.current().withPace(pace));
        source.sendFeedback(Component.translatable("bento-sort.command.pace-set", pace.name()));
        return 1;
    }

    private static int setSortOnOpen(FabricClientCommandSource source, boolean on) {
        ModConfig.replace(ModConfig.current().withSortOnOpen(on));
        source.sendFeedback(Component.translatable(
                on ? "bento-sort.command.sort-on-open-on"
                        : "bento-sort.command.sort-on-open-off"));
        return 1;
    }

    private static int setDepositMode(FabricClientCommandSource source, String written) {
        DepositMode mode;
        try {
            mode = DepositMode.valueOf(written.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendError(Component.translatable("bento-sort.command.unknown-deposit-mode",
                    written, DepositMode.ALWAYS + ", " + DepositMode.PERFORMANCE + ", "
                            + DepositMode.OFF));
            return 0;
        }
        ModConfig.replace(ModConfig.current().withDepositMode(mode));
        source.sendFeedback(Component.translatable("bento-sort.command.deposit-mode-set",
                mode.name()));
        return 1;
    }

    private static int setSortUnknown(FabricClientCommandSource source, boolean on) {
        ModConfig.replace(ModConfig.current().withSortUnknownMenus(on));
        source.sendFeedback(Component.translatable(
                on ? "bento-sort.command.sort-unknown-on"
                        : "bento-sort.command.sort-unknown-off"));
        return 1;
    }

    private static int setGuardBundles(FabricClientCommandSource source, boolean on) {
        ModConfig.replace(ModConfig.current().withGuardBundles(on));
        source.sendFeedback(Component.translatable(
                on ? "bento-sort.command.guard-bundles-on"
                        : "bento-sort.command.guard-bundles-off"));
        return 1;
    }

    private static int setCompact(FabricClientCommandSource source, String written) {
        CompactMode compact;
        try {
            compact = CompactMode.valueOf(written.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendError(Component.translatable("bento-sort.command.unknown-compact", written,
                    CompactMode.AUTO + ", " + CompactMode.FAMILY + ", " + CompactMode.ALL));
            return 0;
        }
        ModConfig.replace(ModConfig.current().withCompact(compact));
        source.sendFeedback(Component.translatable("bento-sort.command.compact-set", compact.name()));
        return 1;
    }

    private static int listFamilies(FabricClientCommandSource source) {
        List<LayoutConfig.FamilyEntry> families = ModConfig.current().families();
        if (families.isEmpty()) {
            source.sendFeedback(Component.translatable("bento-sort.command.no-families"));
            return 0;
        }
        for (int index = 0; index < families.size(); index++) {
            LayoutConfig.FamilyEntry family = families.get(index);
            List<String> members = new ArrayList<>(family.writtenOrder());
            source.sendFeedback(Component.translatable("bento-sort.command.family-line",
                    index + 1, family.id().value(), String.join(", ", members)));
        }
        return families.size();
    }

    private static int addFamily(FabricClientCommandSource source, String id) {
        LayoutConfig config = ModConfig.current();
        for (LayoutConfig.FamilyEntry existing : config.families()) {
            if (existing.id().value().equals(id)) {
                source.sendError(Component.translatable("bento-sort.command.family-exists", id));
                return 0;
            }
        }
        List<LayoutConfig.FamilyEntry> families = new ArrayList<>(config.families());
        families.add(new LayoutConfig.FamilyEntry(FamilyId.of(id), List.of(), List.of()));
        ModConfig.replace(config.withFamilies(families));
        source.sendFeedback(Component.translatable("bento-sort.command.family-added", id,
                families.size()));
        return 1;
    }

    private static int removeFamily(FabricClientCommandSource source, String id) {
        LayoutConfig config = ModConfig.current();
        List<LayoutConfig.FamilyEntry> families = new ArrayList<>(config.families());
        boolean removed = families.removeIf(family -> family.id().value().equals(id));
        if (!removed) {
            source.sendError(Component.translatable("bento-sort.command.no-such-family", id));
            return 0;
        }
        ModConfig.replace(config.withFamilies(families));
        source.sendFeedback(Component.translatable("bento-sort.command.family-removed", id));
        return 1;
    }

    /**
     * Adds one member to a family.
     *
     * <p>A member written with a leading {@code #} is a tag and anything else is an
     * item, so a player writes the same notation here as in the file. Adding a
     * member a family already holds is reported rather than silently repeated,
     * because a repeated member would claim the same item twice and the order it
     * claims would then be down to which copy came first.
     */
    private static int addMember(FabricClientCommandSource source, String id, String member) {
        LayoutConfig config = ModConfig.current();
        List<LayoutConfig.FamilyEntry> families = new ArrayList<>(config.families());
        for (int index = 0; index < families.size(); index++) {
            LayoutConfig.FamilyEntry family = families.get(index);
            if (!family.id().value().equals(id)) {
                continue;
            }
            if (family.tagMembers().contains(stripHash(member))
                    || family.itemMembers().contains(ItemId.parse(member))) {
                source.sendError(Component.translatable("bento-sort.command.member-exists",
                        member, id));
                return 0;
            }
            families.set(index, LayoutConfig.FamilyEntry.of(family.id(),
                    appended(family, member)));
            ModConfig.replace(config.withFamilies(families));
            source.sendFeedback(Component.translatable("bento-sort.command.member-added",
                    member, id));
            return 1;
        }
        source.sendError(Component.translatable("bento-sort.command.no-such-family", id));
        return 0;
    }

    private static List<String> appended(LayoutConfig.FamilyEntry family, String member) {
        List<String> members = new ArrayList<>(family.writtenOrder());
        members.add(member);
        return members;
    }

    private static String stripHash(String member) {
        return member.startsWith("#") ? member.substring(1) : member;
    }

    /**
     * Opens the settings screen.
     *
     * <p>A command is the way in because the mod list is not a dependency: a player
     * who installed the mod without a launcher-side mod menu still has to be able to
     * reach the one setting that is a choice rather than a list.
     */
    private static int openConfig(FabricClientCommandSource source) {
        if (!OptionalScreens.open(null)) {
            source.sendError(Component.translatable("bento-sort.command.no-config-screen"));
            return 0;
        }
        return 1;
    }

    private static int reload(FabricClientCommandSource source) {
        List<String> problems = ModConfig.load();
        if (problems.isEmpty()) {
            source.sendFeedback(Component.translatable("bento-sort.command.reloaded"));
            return 1;
        }
        for (String problem : problems) {
            source.sendError(Component.literal(problem));
        }
        return problems.size();
    }
}
