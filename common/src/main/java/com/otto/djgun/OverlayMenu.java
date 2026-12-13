package com.otto.djgun;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

final class OverlayMenu {
    private static final String COMMAND = "/aiswap overlay ";
    private static final int PAGE_SIZE = 8;
    private static final Identifier TRIDENT = Identifier.fromNamespaceAndPath("minecraft", "trident");

    private OverlayMenu() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var addSource = Commands.argument("source", IdentifierArgument.id())
            .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                MobCatalog.types(ctx.getSource().getLevel()).stream().map(EntityType::getKey), builder))
            .executes(ctx -> add(ctx, true, true))
            .then(Commands.argument("movement", BoolArgumentType.bool())
                .executes(ctx -> add(ctx, BoolArgumentType.getBool(ctx, "movement"), true))
                .then(Commands.argument("facing", BoolArgumentType.bool()).executes(ctx ->
                    add(ctx, BoolArgumentType.getBool(ctx, "movement"), BoolArgumentType.getBool(ctx, "facing")))));
        return Commands.literal("overlay")
            .executes(ctx -> open(ctx.getSource()))
            .then(Commands.literal("nearby").requires(source -> source.getEntity() instanceof ServerPlayer)
                .executes(ctx -> TestMenu.nearby(ctx.getSource().getPlayerOrException(), 1, true))
                .then(Commands.argument("page", IntegerArgumentType.integer(1)).executes(ctx ->
                    TestMenu.nearby(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "page"), true))))
            .then(Commands.literal("select").requires(source -> source.getEntity() instanceof ServerPlayer)
                .then(Commands.argument("mob", UuidArgument.uuid())
                .executes(ctx -> select(ctx, 1)).then(Commands.argument("page", IntegerArgumentType.integer(1))
                    .executes(ctx -> select(ctx, IntegerArgumentType.getInteger(ctx, "page"))))))
            .then(Commands.literal("add").then(Commands.argument("mob", UuidArgument.uuid()).then(addSource)))
            .then(Commands.literal("edit").requires(source -> source.getEntity() instanceof ServerPlayer)
                .then(Commands.argument("mob", UuidArgument.uuid()).then(selectedSource().executes(OverlayMenu::edit))))
            .then(Commands.literal("list").then(Commands.argument("mob", UuidArgument.uuid())
                .executes(ctx -> list(ctx, 1)).then(Commands.argument("page", IntegerArgumentType.integer(1))
                    .executes(ctx -> list(ctx, IntegerArgumentType.getInteger(ctx, "page"))))))
            .then(Commands.literal("remove").then(Commands.argument("mob", UuidArgument.uuid())
                .then(selectedSource().executes(ctx -> remove(ctx, false)))))
            .then(Commands.literal("clear").then(Commands.argument("mob", UuidArgument.uuid()).executes(ctx -> remove(ctx, true))))
            .then(Commands.literal("inherit").then(Commands.argument("mob", UuidArgument.uuid()).executes(OverlayMenu::inherit)))
            .then(targetCommand())
            .then(nativeCommand())
            .then(toggleCommand("movement"))
            .then(toggleCommand("facing"));
    }

    private static int open(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) return TestMenu.open(player, true);
        source.sendSuccess(() -> Component.literal(COMMAND + "add <uuid> <source> [movement] [facing]\n"
            + COMMAND + "list <uuid>\n" + COMMAND + "remove <uuid> <source>\n" + COMMAND + "clear <uuid>\n"
            + COMMAND + "movement|facing <uuid> <source> <true|false>\n"
            + COMMAND + "native <uuid> <true|false> [movement] [facing]\n"
            + COMMAND + "target <uuid> <source|native|none|inherit>"), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> targetCommand() {
        var host = Commands.argument("mob", UuidArgument.uuid());
        OverlayTargets.options(host, OverlayMenu::setAuthority);
        host.then(Commands.literal("inherit").executes(ctx -> setAuthority(ctx, null)));
        return Commands.literal("target").then(host);
    }

    private static int setAuthority(CommandContext<CommandSourceStack> ctx, String choice) throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        if (OverlayTargets.NATIVE.equals(choice) && !EntityHosts.keepsNativeAi(host)) {
            return fail(ctx, "请先开启保留原生 AI 并添加叠加来源。");
        }
        if (choice != null && !OverlayTargets.NATIVE.equals(choice) && !OverlayTargets.NONE.equals(choice)
            && EntityHosts.overlays(host).stream().noneMatch(entry -> entry.id().toString().equals(choice) && OverlayTargets.canLead(entry.id()))) {
            return fail(ctx, "请选择一个已添加且能提供攻击目标的来源。");
        }
        EntityHosts.setTargetAuthority(host, choice);
        if (ctx.getSource().getEntity() instanceof ServerPlayer player) return show(player, host, 1);
        ctx.getSource().sendSuccess(() -> authorityStatus(host), false);
        return 1;
    }

    private static Component authorityStatus(Entity host) {
        String authority = OverlayTargets.authority(host);
        return Component.literal("攻击目标权威 · " + switch (authority) {
            case OverlayTargets.NONE -> "独立选择";
            case OverlayTargets.NATIVE -> "原生 AI";
            default -> authority;
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> nativeCommand() {
        return Commands.literal("native")
            .then(Commands.literal("inherit").then(Commands.argument("mob", UuidArgument.uuid())
                .executes(OverlayMenu::inheritNative)))
            .then(Commands.argument("mob", UuidArgument.uuid())
                .executes(ctx -> nativeSettings(ctx, null, null, null))
                .then(Commands.argument("enabled", BoolArgumentType.bool())
                    .executes(ctx -> nativeSettings(ctx, BoolArgumentType.getBool(ctx, "enabled"), null, null))
                    .then(Commands.argument("movement", BoolArgumentType.bool())
                        .executes(ctx -> nativeSettings(ctx, BoolArgumentType.getBool(ctx, "enabled"),
                            BoolArgumentType.getBool(ctx, "movement"), null))
                        .then(Commands.argument("facing", BoolArgumentType.bool()).executes(ctx ->
                            nativeSettings(ctx, BoolArgumentType.getBool(ctx, "enabled"),
                                BoolArgumentType.getBool(ctx, "movement"), BoolArgumentType.getBool(ctx, "facing")))))))
            .then(Commands.literal("movement").then(Commands.argument("mob", UuidArgument.uuid())
                .then(Commands.argument("enabled", BoolArgumentType.bool())
                    .executes(ctx -> nativeSettings(ctx, null, BoolArgumentType.getBool(ctx, "enabled"), null)))))
            .then(Commands.literal("facing").then(Commands.argument("mob", UuidArgument.uuid())
                .then(Commands.argument("enabled", BoolArgumentType.bool())
                    .executes(ctx -> nativeSettings(ctx, null, null, BoolArgumentType.getBool(ctx, "enabled"))))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> selectedSource() {
        return Commands.argument("source", IdentifierArgument.id()).suggests((ctx, builder) -> {
            var host = ctx.getSource().getLevel().getEntity(UuidArgument.getUuid(ctx, "mob"));
            return host == null ? builder.buildFuture() : SharedSuggestionProvider.suggestResource(
                EntityHosts.overlays(host).stream().map(OverlaySource::id), builder);
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> toggleCommand(String setting) {
        return Commands.literal(setting).then(Commands.argument("mob", UuidArgument.uuid())
            .then(selectedSource().then(Commands.argument("enabled", BoolArgumentType.bool())
                .executes(ctx -> toggle(ctx, setting.equals("movement"), BoolArgumentType.getBool(ctx, "enabled"))))));
    }

    private static int select(CommandContext<CommandSourceStack> ctx, int page) throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        return host == null ? 0 : show(ctx.getSource().getPlayerOrException(), host, page);
    }

    static int show(ServerPlayer player, Entity host, int requestedPage) {
        return SelectorMenu.sources(player, host, requestedPage, true);
    }

    private static int edit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        var entry = find(EntityHosts.overlays(host), IdentifierArgument.getId(ctx, "source"));
        return entry == null ? missing(ctx) : showSource(ctx.getSource().getPlayerOrException(), host, entry);
    }

    private static int showSource(ServerPlayer player, Entity host, OverlaySource entry) {
        String key = host.getUUID() + " " + entry.id();
        var buttons = new ArrayList<>(List.of(
            SelectorMenu.button(entry.movement() ? "关闭移动" : "开启移动", COMMAND + "movement " + key + " " + !entry.movement()),
            SelectorMenu.button(entry.facing() ? "关闭朝向" : "开启朝向", COMMAND + "facing " + key + " " + !entry.facing()),
            SelectorMenu.button("移除此来源", COMMAND + "remove " + key),
            SelectorMenu.button("管理已添加来源", COMMAND + "list " + host.getUUID()),
            SelectorMenu.button("返回叠加列表", COMMAND + "select " + host.getUUID() + " " + pageOf(player, entry.id()))));
        if (OverlayTargets.canLead(entry.id())) addAuthorityButton(buttons, host, entry.id().toString());
        return SelectorMenu.show(player, "配置叠加来源", SelectorMenu.details(host).append("\n").append(settings(entry))
            .append("\n").append(authorityStatus(host)), buttons);
    }

    private static void addAuthorityButton(List<ActionButton> buttons, Entity host, String choice) {
        boolean selected = choice.equals(OverlayTargets.authority(host));
        buttons.add(SelectorMenu.button(selected ? "取消目标权威" : "设为目标权威",
            COMMAND + "target " + host.getUUID() + " " + (selected ? OverlayTargets.NONE : choice)));
    }

    private static int nativeSettings(CommandContext<CommandSourceStack> ctx, Boolean enabled, Boolean movement, Boolean facing)
        throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        if (!(host instanceof Mob mob)) return fail(ctx, "此宿主没有可保留的生物 AI。");
        var current = EntityHosts.nativeOverlay(mob);
        var settings = current.withSettings(enabled, movement, facing);
        if (enabled != null || movement != null || facing != null) EntityHosts.setNativeOverlay(mob, settings);
        if (ctx.getSource().getEntity() instanceof ServerPlayer player) return showNative(player, mob, settings);
        ctx.getSource().sendSuccess(() -> nativeStatus(settings), false);
        return 1;
    }

    private static int inheritNative(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        if (!(host instanceof Mob mob)) return fail(ctx, "此宿主没有可保留的生物 AI。");
        EntityHosts.inheritNativeOverlay(mob);
        var settings = EntityHosts.nativeOverlay(mob);
        if (ctx.getSource().getEntity() instanceof ServerPlayer player) return showNative(player, mob, settings);
        ctx.getSource().sendSuccess(() -> nativeStatus(settings), false);
        return 1;
    }

    private static int showNative(ServerPlayer player, Mob host, OverlayNative settings) {
        String command = COMMAND + "native ";
        String id = host.getUUID().toString();
        var buttons = new ArrayList<>(List.of(
            SelectorMenu.button(settings.enabled() ? "关闭保留原生 AI" : "开启保留原生 AI", command + id + " " + !settings.enabled()),
            SelectorMenu.button(settings.movement() ? "关闭原生移动" : "开启原生移动", command + "movement " + id + " " + !settings.movement()),
            SelectorMenu.button(settings.facing() ? "关闭原生朝向" : "开启原生朝向", command + "facing " + id + " " + !settings.facing()),
            SelectorMenu.button("恢复继承原生 AI 设置", command + "inherit " + id),
            SelectorMenu.button("返回叠加列表", COMMAND + "select " + id)));
        if (EntityHosts.keepsNativeAi(host)) addAuthorityButton(buttons, host, OverlayTargets.NATIVE);
        var body = SelectorMenu.details(host).append("\n").append(nativeStatus(settings)).append("\n").append(authorityStatus(host));
        if (!EntityHosts.hasOverlays(host)) body.append("\n添加叠加来源后应用这些设置。");
        return SelectorMenu.show(player, "保留原生 AI", body, buttons);
    }

    private static void addNativeButton(List<ActionButton> buttons, Entity host) {
        if (!(host instanceof Mob)) return;
        var settings = EntityHosts.nativeOverlay(host);
        buttons.add(SelectorMenu.button(Component.literal("保留原生 AI · " + onOff(settings.enabled())),
            nativeStatus(settings), COMMAND + "native " + host.getUUID()));
    }

    private static Component nativeStatus(OverlayNative settings) {
        return Component.literal("保留原生 AI " + onOff(settings.enabled()) + " · 移动 " + onOff(settings.movement())
            + " · 朝向 " + onOff(settings.facing()));
    }

    private static String onOff(boolean enabled) {
        return enabled ? "开" : "关";
    }

    private static int add(CommandContext<CommandSourceStack> ctx, boolean movement, boolean facing) throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        var id = IdentifierArgument.getId(ctx, "source");
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null || !MobCatalog.types(ctx.getSource().getLevel()).contains(type)) return fail(ctx, "找不到这个实体 AI。");
        if (host instanceof Mob mob && mob.isNoAi()) return fail(ctx, "此实体已设置 NoAI。");
        var entries = new ArrayList<>(EntityHosts.overlays(host));
        var existing = find(entries, id);
        if (existing != null) return updated(ctx, host, existing);

        Optional<UUID> returnTo = Optional.empty();
        if (id.equals(TRIDENT)) {
            if (ctx.getSource().getEntity() instanceof ServerPlayer player && Guidance.canReturnTo(host, player)) {
                returnTo = Optional.of(player.getUUID());
            } else if (Guidance.tridentOwner(host) == null) {
                return fail(ctx, "三叉戟 AI 需要同维度的回航目标。请让附近玩家添加此来源。");
            }
        }
        var entry = new OverlaySource(id, movement, facing, returnTo);
        entries.add(entry);
        OverlayRules.makeManual(host);
        EntityHosts.setOverlays(host, entries);
        RandomAI.manualOverride(host, ctx.getSource().getServer());
        return updated(ctx, host, entry);
    }

    private static int toggle(CommandContext<CommandSourceStack> ctx, boolean movement, boolean enabled) throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        var entries = new ArrayList<>(EntityHosts.overlays(host));
        var entry = find(entries, IdentifierArgument.getId(ctx, "source"));
        if (entry == null) return missing(ctx);
        var changed = new OverlaySource(entry.id(), movement ? enabled : entry.movement(), movement ? entry.facing() : enabled, entry.returnTo());
        entries.set(entries.indexOf(entry), changed);
        OverlayRules.makeManual(host);
        EntityHosts.setOverlays(host, entries);
        return updated(ctx, host, changed);
    }

    private static int remove(CommandContext<CommandSourceStack> ctx, boolean all) throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        var entries = new ArrayList<>(EntityHosts.overlays(host));
        Identifier id = all ? null : IdentifierArgument.getId(ctx, "source");
        if (all) entries.clear();
        else if (!entries.removeIf(entry -> entry.id().equals(id))) return missing(ctx);
        if (all) EntityHosts.setOverlayRuleAssignment(host, OverlayRules.MANUAL);
        else OverlayRules.makeManual(host);
        if (all || id.toString().equals(EntityHosts.targetAuthority(host))) EntityHosts.setTargetAuthority(host, null);
        EntityHosts.setOverlays(host, entries);
        if (ctx.getSource().getEntity() instanceof ServerPlayer player) return show(player, host, pageOf(player, id));
        ctx.getSource().sendSuccess(() -> Component.literal("叠加来源剩余 " + entries.size() + " 个。"), false);
        return 1;
    }

    private static int inherit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        var source = ctx.getSource();
        EntityHosts.setOverlays(host, List.of());
        if (EntityHosts.current(host) != null) EntityHosts.apply(host, null);
        EntityHosts.setOverlayRuleAssignment(host, null);
        EntityHosts.setTargetAuthority(host, null);
        RandomAI.clearSelection(host);
        OverlayRules.load(source.getServer()).reconcile(host);
        RandomAI.queue(host, source.getServer());
        if (source.getEntity() instanceof ServerPlayer player) return show(player, host, 1);
        source.sendSuccess(() -> Component.literal("已恢复继承叠加规则。"), false);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx, int requestedPage) throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        var entries = EntityHosts.overlays(host);
        var summary = SelectorMenu.details(host).append("\n已叠加 " + entries.size() + " 个来源\n").append(authorityStatus(host));
        if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
            int pages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
            int page = Math.min(requestedPage, pages);
            int first = (page - 1) * PAGE_SIZE;
            var buttons = new ArrayList<ActionButton>();
            for (var entry : entries.subList(first, Math.min(entries.size(), first + PAGE_SIZE))) {
                var type = BuiltInRegistries.ENTITY_TYPE.getOptional(entry.id()).orElse(null);
                var label = type == null ? Component.literal(entry.id().toString()) : type.getDescription();
                buttons.add(SelectorMenu.button(label, settings(entry), COMMAND + "edit " + host.getUUID() + " " + entry.id()));
            }
            String list = COMMAND + "list " + host.getUUID() + " ";
            if (page > 1) buttons.add(SelectorMenu.button("上一页", list + (page - 1)));
            if (page < pages) buttons.add(SelectorMenu.button("下一页", list + (page + 1)));
            addNativeButton(buttons, host);
            if (EntityHosts.overlayRuleAssignment(host) != null && !OverlayRules.MANUAL.equals(EntityHosts.overlayRuleAssignment(host))) {
                buttons.add(SelectorMenu.button("继承规则的目标权威", COMMAND + "target " + host.getUUID() + " inherit"));
            }
            if (!entries.isEmpty()) buttons.add(SelectorMenu.button("清空叠加来源", COMMAND + "clear " + host.getUUID()));
            buttons.add(SelectorMenu.button("选择 AI 来源", COMMAND + "select " + host.getUUID()));
            if (pages > 1) summary.append(" · 第 " + page + " / " + pages + " 页");
            return SelectorMenu.show(player, "管理叠加来源", summary, buttons);
        }
        if (host instanceof Mob) summary.append("\n").append(nativeStatus(EntityHosts.nativeOverlay(host)));
        for (var entry : entries) summary.append("\n").append(settings(entry));
        ctx.getSource().sendSuccess(() -> summary, false);
        return 1;
    }

    private static int updated(CommandContext<CommandSourceStack> ctx, Entity host, OverlaySource entry) {
        if (ctx.getSource().getEntity() instanceof ServerPlayer player) return showSource(player, host, entry);
        ctx.getSource().sendSuccess(() -> settings(entry), false);
        return 1;
    }

    private static OverlaySource find(List<OverlaySource> entries, Identifier id) {
        return entries.stream().filter(entry -> entry.id().equals(id)).findFirst().orElse(null);
    }

    private static int pageOf(ServerPlayer player, Identifier id) {
        var type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        int index = type == null ? -1 : MobCatalog.types(player.level()).indexOf(type);
        return index < 0 ? 1 : index / SelectorMenu.PAGE_SIZE + 1;
    }

    static Component settings(OverlaySource entry) {
        return Component.literal(entry.id() + " · 移动 " + (entry.movement() ? "开" : "关") + " · 朝向 " + (entry.facing() ? "开" : "关"));
    }

    private static int missing(CommandContext<CommandSourceStack> ctx) {
        return fail(ctx, "此实体没有叠加这个 AI 来源。");
    }

    private static int fail(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendFailure(Component.literal(message));
        return 0;
    }
}
