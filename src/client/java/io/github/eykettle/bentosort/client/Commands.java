package io.github.eykettle.bentosort.client;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.config.ConfigStore;
import io.github.eykettle.bentosort.config.LayoutConfig;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMember;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** Commands change the same store as the screen and report whether it persisted. */
final class Commands {

    private Commands() {
    }

    static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
                dispatcher.register(root(ModConfig.store())));
    }

    static LiteralArgumentBuilder<FabricClientCommandSource> root(ConfigStore store) {
        return ClientCommands.literal("bentosort")
                .then(ClientCommands.literal("width")
                        .then(ClientCommands.argument("policy", StringArgumentType.word())
                                .executes(ctx -> setWidth(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "policy"), store))))
                .then(ClientCommands.literal("pace")
                        .then(ClientCommands.argument("pace", StringArgumentType.word())
                                .executes(ctx -> setPace(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "pace"), store))))
                .then(ClientCommands.literal("compact")
                        .then(ClientCommands.argument("mode", StringArgumentType.word())
                                .executes(ctx -> setCompact(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "mode"), store))))
                .then(ClientCommands.literal("sort-on-open")
                        .then(ClientCommands.argument("on", BoolArgumentType.bool())
                                .executes(ctx -> setSortOnOpen(ctx.getSource(),
                                        BoolArgumentType.getBool(ctx, "on"), store))))
                .then(ClientCommands.literal("deposit-mode")
                        .then(ClientCommands.argument("mode", StringArgumentType.word())
                                .executes(ctx -> setDepositMode(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "mode"), store))))
                .then(ClientCommands.literal("differential-sort")
                        .then(ClientCommands.argument("on", BoolArgumentType.bool())
                                .executes(ctx -> setDifferentialSort(ctx.getSource(),
                                        BoolArgumentType.getBool(ctx, "on"), store))))
                .then(ClientCommands.literal("always-deposit")
                        .then(ClientCommands.argument("on", BoolArgumentType.bool())
                                .executes(ctx -> setAlwaysDeposit(ctx.getSource(),
                                        BoolArgumentType.getBool(ctx, "on"), store))))
                .then(ClientCommands.literal("sort-unknown")
                        .then(ClientCommands.argument("on", BoolArgumentType.bool())
                                .executes(ctx -> setSortUnknown(ctx.getSource(),
                                        BoolArgumentType.getBool(ctx, "on"), store))))
                .then(ClientCommands.literal("guard-bundles")
                        .then(ClientCommands.argument("on", BoolArgumentType.bool())
                                .executes(ctx -> setGuardBundles(ctx.getSource(),
                                        BoolArgumentType.getBool(ctx, "on"), store))))
                .then(ClientCommands.literal("family")
                        .then(ClientCommands.literal("list")
                                .executes(ctx -> listFamilies(ctx.getSource(), store)))
                        .then(ClientCommands.literal("add")
                                .then(ClientCommands.argument("id", StringArgumentType.word())
                                        .executes(ctx -> addFamily(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "id"), store))))
                        .then(ClientCommands.literal("remove")
                                .then(ClientCommands.argument("id", StringArgumentType.word())
                                        .executes(ctx -> removeFamily(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "id"), store))))
                        .then(ClientCommands.literal("member")
                                .then(ClientCommands.argument("id", StringArgumentType.word())
                                        .then(ClientCommands.argument("member", StringArgumentType.greedyString())
                                                .executes(ctx -> addMember(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "id"),
                                                        StringArgumentType.getString(ctx, "member"), store))))))
                .then(ClientCommands.literal("reload")
                        .executes(ctx -> reload(ctx.getSource(), store)))
                .then(ClientCommands.literal("config")
                        .executes(ctx -> openConfig(ctx.getSource())));
    }

    private static int setWidth(FabricClientCommandSource source, String written, ConfigStore store) {
        RegionWidthPolicy policy;
        try {
            policy = RegionWidthPolicy.valueOf(written.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendError(Component.translatable("bento-sort.command.unknown-policy", written,
                    RegionWidthPolicy.GREEDY + ", " + RegionWidthPolicy.EVEN));
            return 0;
        }
        return ConfigFeedback.command(source, store.replace(store.current().withWidthPolicy(policy)),
                Component.translatable("bento-sort.command.width-set", policy.name()));
    }

    private static int setPace(FabricClientCommandSource source, String written, ConfigStore store) {
        ClickPace pace;
        try {
            pace = ClickPace.valueOf(written.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendError(Component.translatable("bento-sort.command.unknown-pace", written,
                    ClickPace.INSTANT + ", " + ClickPace.PACED));
            return 0;
        }
        return ConfigFeedback.command(source, store.replace(store.current().withPace(pace)),
                Component.translatable("bento-sort.command.pace-set", pace.name()));
    }

    private static int setSortOnOpen(FabricClientCommandSource source, boolean on, ConfigStore store) {
        return ConfigFeedback.command(source, store.replace(store.current().withSortOnOpen(on)),
                Component.translatable(on ? "bento-sort.command.sort-on-open-on"
                        : "bento-sort.command.sort-on-open-off"));
    }

    private static int setDepositMode(FabricClientCommandSource source, String written, ConfigStore store) {
        DepositMode mode;
        try {
            mode = DepositMode.valueOf(written.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendError(Component.translatable("bento-sort.command.unknown-deposit-mode",
                    written, DepositMode.ALWAYS + ", " + DepositMode.PERFORMANCE + ", " + DepositMode.OFF));
            return 0;
        }
        return ConfigFeedback.command(source, store.replace(store.current().withDepositMode(mode)),
                Component.translatable("bento-sort.command.deposit-mode-set", mode.name()));
    }

    private static int setDifferentialSort(FabricClientCommandSource source, boolean on,
            ConfigStore store) {
        return ConfigFeedback.command(source,
                store.replace(store.current().withDifferentialSort(on)),
                Component.translatable(on ? "bento-sort.command.differential-sort-on"
                        : "bento-sort.command.differential-sort-off"));
    }

    private static int setAlwaysDeposit(FabricClientCommandSource source, boolean on,
            ConfigStore store) {
        return ConfigFeedback.command(source,
                store.replace(store.current().withAlwaysDeposit(on)),
                Component.translatable(on ? "bento-sort.command.always-deposit-on"
                        : "bento-sort.command.always-deposit-off"));
    }

    private static int setSortUnknown(FabricClientCommandSource source, boolean on, ConfigStore store) {
        return ConfigFeedback.command(source, store.replace(store.current().withSortUnknownMenus(on)),
                Component.translatable(on ? "bento-sort.command.sort-unknown-on"
                        : "bento-sort.command.sort-unknown-off"));
    }

    private static int setGuardBundles(FabricClientCommandSource source, boolean on, ConfigStore store) {
        return ConfigFeedback.command(source, store.replace(store.current().withGuardBundles(on)),
                Component.translatable(on ? "bento-sort.command.guard-bundles-on"
                        : "bento-sort.command.guard-bundles-off"));
    }

    private static int setCompact(FabricClientCommandSource source, String written, ConfigStore store) {
        CompactMode compact;
        try {
            compact = CompactMode.valueOf(written.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendError(Component.translatable("bento-sort.command.unknown-compact", written,
                    CompactMode.AUTO + ", " + CompactMode.FAMILY + ", " + CompactMode.ALL));
            return 0;
        }
        return ConfigFeedback.command(source, store.replace(store.current().withCompact(compact)),
                Component.translatable("bento-sort.command.compact-set", compact.name()));
    }

    private static int listFamilies(FabricClientCommandSource source, ConfigStore store) {
        List<LayoutConfig.FamilyEntry> families = store.current().families();
        if (families.isEmpty()) {
            source.sendFeedback(Component.translatable("bento-sort.command.no-families"));
            return 0;
        }
        for (int index = 0; index < families.size(); index++) {
            LayoutConfig.FamilyEntry family = families.get(index);
            source.sendFeedback(Component.translatable("bento-sort.command.family-line",
                    index + 1, family.id().value(), String.join(", ", family.writtenOrder())));
        }
        return families.size();
    }

    private static int addFamily(FabricClientCommandSource source, String id, ConfigStore store) {
        LayoutConfig config = store.current();
        for (LayoutConfig.FamilyEntry existing : config.families()) {
            if (existing.id().value().equals(id)) {
                source.sendError(Component.translatable("bento-sort.command.family-exists", id));
                return 0;
            }
        }
        List<LayoutConfig.FamilyEntry> families = new ArrayList<>(config.families());
        families.add(new LayoutConfig.FamilyEntry(FamilyId.of(id), List.of()));
        return ConfigFeedback.command(source, store.replace(config.withFamilies(families)),
                Component.translatable("bento-sort.command.family-added", id, families.size()));
    }

    private static int removeFamily(FabricClientCommandSource source, String id, ConfigStore store) {
        LayoutConfig config = store.current();
        List<LayoutConfig.FamilyEntry> families = new ArrayList<>(config.families());
        if (!families.removeIf(family -> family.id().value().equals(id))) {
            source.sendError(Component.translatable("bento-sort.command.no-such-family", id));
            return 0;
        }
        return ConfigFeedback.command(source, store.replace(config.withFamilies(families)),
                Component.translatable("bento-sort.command.family-removed", id));
    }

    private static int addMember(FabricClientCommandSource source, String id, String member, ConfigStore store) {
        FamilyMember parsed;
        try {
            parsed = FamilyMember.parse(member.strip());
        } catch (IllegalArgumentException invalid) {
            source.sendError(Component.translatable("bento-sort.command.invalid-member", member));
            return 0;
        }
        LayoutConfig config = store.current();
        List<LayoutConfig.FamilyEntry> families = new ArrayList<>(config.families());
        for (int index = 0; index < families.size(); index++) {
            LayoutConfig.FamilyEntry family = families.get(index);
            if (!family.id().value().equals(id)) {
                continue;
            }
            if (family.members().stream().anyMatch(existing -> existing.selectorKey().equals(parsed.selectorKey()))) {
                source.sendError(Component.translatable("bento-sort.command.member-exists", member, id));
                return 0;
            }
            List<FamilyMember> members = new ArrayList<>(family.members());
            members.add(parsed);
            families.set(index, new LayoutConfig.FamilyEntry(family.id(), members));
            return ConfigFeedback.command(source, store.replace(config.withFamilies(families)),
                    Component.translatable("bento-sort.command.member-added", member, id));
        }
        source.sendError(Component.translatable("bento-sort.command.no-such-family", id));
        return 0;
    }

    private static int openConfig(FabricClientCommandSource source) {
        if (!OptionalScreens.open(null)) {
            source.sendError(Component.translatable("bento-sort.command.no-config-screen"));
            return 0;
        }
        return 1;
    }

    private static int reload(FabricClientCommandSource source, ConfigStore store) {
        List<String> problems = store.load();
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
