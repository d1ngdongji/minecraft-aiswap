package com.otto.djgun;

import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.ParsedTemplate;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;

final class SelectorMenu {
    static final int PAGE_SIZE = 9;
    private static final int NEARBY_SIZE = 8;
    private static final int SEARCH_LENGTH = 64;

    private SelectorMenu() {}

    private enum Filter {
        ALL("全部"), MONSTER("怪物"), OTHER("其他生物"), GUIDANCE("导航"), MODDED("模组");

        final String label;

        Filter(String label) {
            this.label = label;
        }

        boolean matches(EntityType<?> type, String query) {
            var id = EntityType.getKey(type);
            boolean inGroup = switch (this) {
                case ALL -> true;
                case MONSTER -> type.getCategory() == MobCategory.MONSTER;
                case OTHER -> type.getCategory() != MobCategory.MONSTER && !Guidance.TYPES.contains(type);
                case GUIDANCE -> Guidance.TYPES.contains(type);
                case MODDED -> !id.getNamespace().equals("minecraft");
            };
            return inGroup && SourceSearch.matches(type, query);
        }
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var browse = Commands.literal("browse").requires(source -> source.getEntity() instanceof ServerPlayer);
        for (boolean overlay : List.of(false, true)) {
            var target = Commands.argument("mob", UuidArgument.uuid());
            var page = Commands.argument("page", IntegerArgumentType.integer(0));
            for (var filter : Filter.values()) {
                page.then(Commands.literal(filter.name())
                    .executes(ctx -> browse(ctx, overlay, filter, ""))
                    .then(Commands.argument("query", StringArgumentType.greedyString()).executes(ctx ->
                        browse(ctx, overlay, filter, StringArgumentType.getString(ctx, "query")))));
            }
            browse.then(Commands.literal(overlay ? "overlay" : "replace").then(target.then(page)));
        }
        return browse;
    }

    private static int browse(CommandContext<CommandSourceStack> ctx, boolean overlay, Filter filter, String input)
        throws CommandSyntaxException {
        var host = TestMenu.resolve(ctx);
        if (host == null) return 0;
        String query = input.replaceFirst("^q=", "").strip().toLowerCase(Locale.ROOT);
        if (query.length() > SEARCH_LENGTH) return 0;
        return sources(ctx.getSource().getPlayerOrException(), host, IntegerArgumentType.getInteger(ctx, "page"), overlay, filter, query);
    }

    static int nearby(ServerPlayer player, int requestedPage, boolean overlay) {
        var hosts = player.level().getEntitiesOfClass(Entity.class, player.getBoundingBox().inflate(TestMenu.RANGE),
            host -> EntityHosts.selectable(host) && player.distanceToSqr(host) <= TestMenu.RANGE * TestMenu.RANGE && player.hasLineOfSight(host));
        hosts.sort(Comparator.<Entity>comparingDouble(player::distanceToSqr).thenComparingInt(Entity::getId));
        int pages = Math.max(1, Math.ceilDiv(hosts.size(), NEARBY_SIZE));
        int page = Math.min(requestedPage, pages);
        int first = (page - 1) * NEARBY_SIZE;
        String prefix = overlay ? "/aiswap overlay " : "/aiswap ";
        String nearby = prefix + "nearby ";
        var buttons = new ArrayList<ActionButton>();
        buttons.add(button("刷新附近实体", nearby + page));
        buttons.add(button(text("世界规则", ChatFormatting.GOLD), Component.literal("影响整个世界的设置"), "/aiswap settings"));
        for (var host : hosts.subList(first, Math.min(first + NEARBY_SIZE, hosts.size()))) {
            var label = host.getName().copy().append(text("  " + Math.round(player.distanceTo(host)) + " 格  #" + host.getId(), ChatFormatting.GRAY));
            buttons.add(button(label, details(host).append("\n当前 AI：").append(current(host)), prefix + "select " + host.getUUID()));
        }
        if (page > 1) buttons.add(button("< 上一页", nearby + (page - 1)));
        if (page < pages) buttons.add(button("下一页 >", nearby + (page + 1)));
        var body = hosts.isEmpty() ? Component.literal("24 格内没有可见实体。靠近后刷新，或直接设置世界规则。")
            : Component.literal("24 格内可见 · 由近到远 · " + hosts.size() + " 个实体 · " + page + " / " + pages);
        return show(player, overlay ? "AI 选择器 · 选择叠加目标" : "AI 选择器 · 附近实体", body, buttons);
    }

    static int sources(ServerPlayer player, Entity host, int page, boolean overlay) {
        return sources(player, host, page, overlay, Filter.ALL, "");
    }

    private static int sources(ServerPlayer player, Entity host, int requestedPage, boolean overlay, Filter filter, String query) {
        String id = host.getUUID().toString();
        String mode = overlay ? "overlay" : "replace";
        String browse = "/aiswap browse " + mode + " " + id + " ";
        String suffix = " " + filter.name() + (query.isEmpty() ? "" : " q=" + query);
        String select = "/aiswap select " + id;
        String stack = "/aiswap overlay select " + id;
        var buttons = new ArrayList<ActionButton>();
        if (requestedPage == 0) {
            for (var group : Filter.values()) {
                var label = group == filter ? text("[" + group.label + "]", ChatFormatting.AQUA) : Component.literal(group.label);
                buttons.add(submit(label, browse + "1 " + group.name() + " q=$(query)"));
            }
            buttons.add(button("清除筛选", overlay ? stack : select));
            buttons.add(button("返回列表", browse + "1" + suffix));
            var prompt = Component.literal("输入原版中文名、英文名或部分 ID，再点击分类搜索。\n留空可浏览整个分类，例如「导航」。");
            return show(player, "查找 AI 来源", prompt, buttons,
                List.of(input("query", "关键词 · 例如 僵尸、zombie 或模组 ID", query, SEARCH_LENGTH)), 2);
        }
        var configured = EntityHosts.overlays(host);
        boolean noAi = host instanceof Mob mob && mob.isNoAi();
        var options = MobCatalog.types(player.level()).stream().filter(type -> filter.matches(type, query))
            .filter(type -> !noAi || overlay && configured.stream().anyMatch(entry -> entry.id().equals(EntityType.getKey(type))))
            .toList();
        int pages = Math.max(1, Math.ceilDiv(options.size(), PAGE_SIZE));
        int page = Math.min(requestedPage, pages);
        int first = (page - 1) * PAGE_SIZE;
        var body = details(host).append("\n当前 AI：").append(current(host).copy().withStyle(ChatFormatting.GREEN));
        if (noAi) body.append(text("\n已设置 NoAI，不能添加或替换 AI。", ChatFormatting.YELLOW));
        else if (overlay && EntityHosts.current(host) != null) body.append(text("\n添加来源将结束单源替换。", ChatFormatting.YELLOW));
        else if (!overlay && !configured.isEmpty()) body.append(text("\n替换或恢复将清空叠加来源。", ChatFormatting.YELLOW));
        else body.append(overlay ? "\n点击添加来源，点击已添加项可配置。" : "\n点击来源立即替换，悬停查看 ID。");
        buttons.add(button(text(overlay ? "替换 AI" : "[替换 AI]", overlay ? ChatFormatting.WHITE : ChatFormatting.AQUA),
            Component.literal("只使用一个 AI 来源"), "/aiswap browse replace " + id + " " + page + suffix));
        buttons.add(button(text(overlay ? "[叠加 AI]" : "叠加 AI", overlay ? ChatFormatting.AQUA : ChatFormatting.WHITE),
            Component.literal("让多个来源一起运行"), "/aiswap browse overlay " + id + " " + page + suffix));
        buttons.add(button(text("世界规则", ChatFormatting.GOLD), Component.literal("影响所有维度，不仅是当前实体"),
            "/aiswap settings " + mode + "." + id));
        if (!noAi) {
            if (!query.isEmpty()) body.append(text("\n关键词：" + query, ChatFormatting.AQUA));
            if (options.isEmpty()) body.append(text("\n没有匹配的来源，请清除筛选或更换关键词。", ChatFormatting.YELLOW));
            if (pages > 1) buttons.add(button(page > 1 ? "< 上一页" : "< 末页", browse + (page > 1 ? page - 1 : pages) + suffix));
            buttons.add(button(text("搜索与分类", ChatFormatting.YELLOW), Component.literal("按中文名、英文名、ID 或分类查找"), browse + "0" + suffix));
            if (pages > 1) buttons.add(button(page < pages ? "下一页 >" : "首页 >", browse + (page < pages ? page + 1 : 1) + suffix));
            else {
                buttons.add(button("全部来源", overlay ? stack : select));
                buttons.add(button("换个实体", overlay ? "/aiswap overlay nearby" : "/aiswap nearby"));
            }
        }
        for (var type : options.subList(first, Math.min(first + PAGE_SIZE, options.size()))) {
            buttons.add(sourceButton(host, type, overlay, configured));
        }
        if (overlay) {
            if (host instanceof Mob) buttons.add(button("原生 AI 设置", "/aiswap overlay native " + id));
            if (!configured.isEmpty()) buttons.add(button("管理来源 · " + configured.size(), "/aiswap overlay list " + id));
            if (OverlayRules.MANUAL.equals(EntityHosts.overlayRuleAssignment(host)))
                buttons.add(button("恢复继承规则", "/aiswap overlay inherit " + id));
        } else if (EntityHosts.current(host) != null || !configured.isEmpty()) {
            buttons.add(button(text("恢复原生 AI", ChatFormatting.YELLOW), Component.literal("移除替换和叠加来源"), "/aiswap apply " + id + " restore"));
        }
        if (noAi || pages > 1) buttons.add(button("换个实体", overlay ? "/aiswap overlay nearby" : "/aiswap nearby"));
        String title = "AI 选择器 · " + filter.label + " (" + options.size() + ") · " + page + " / " + pages;
        return show(player, title, body, buttons, List.of(), 3);
    }

    private static ActionButton sourceButton(Entity host, EntityType<?> type, boolean overlay, List<OverlaySource> configured) {
        var source = EntityType.getKey(type);
        var entry = configured.stream().filter(item -> item.id().equals(source)).findFirst().orElse(null);
        boolean active = overlay ? entry != null : EntityHosts.current(host) == type;
        boolean nativeAi = !overlay && type == host.getType();
        var label = type.getDescription().copy();
        if (active) label.append(" ✓").withStyle(ChatFormatting.GREEN);
        else if (nativeAi) label.append(" · 原生").withStyle(ChatFormatting.AQUA);
        var hint = Component.literal(source.toString()).append("\n");
        if (overlay) hint.append(entry == null ? Component.literal("添加到叠加列表") : OverlayMenu.settings(entry));
        else hint.append(nativeAi ? "恢复宿主原生 AI" : "替换当前 AI");
        String action = !overlay ? "/aiswap apply " : entry == null ? "/aiswap overlay add " : "/aiswap overlay edit ";
        return button(label, hint, action + host.getUUID() + " " + source);
    }

    static Component current(Entity host) {
        if (EntityHosts.hasOverlays(host)) return Component.literal("叠加 " + EntityHosts.overlays(host).size() + " 个来源");
        var profile = EntityHosts.current(host);
        return profile == null ? Component.literal("原生") : profile.getDescription();
    }

    static MutableComponent details(Entity host) {
        return host.getName().copy().append("  #" + host.getId() + "  (" + host.getBlockX() + ", " + host.getBlockY() + ", " + host.getBlockZ() + ")");
    }

    static MutableComponent text(String label, ChatFormatting color) {
        return Component.literal(label).withStyle(color);
    }

    static Input input(String key, String label, String value, int length) {
        return new Input(key, new TextInput(290, Component.literal(label), true, value, length, Optional.empty()));
    }

    static ActionButton submit(Component label, String template) {
        var parsed = ParsedTemplate.CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(template)).getOrThrow();
        return new ActionButton(new CommonButtonData(label, 145), Optional.of(new CommandTemplate(parsed)));
    }

    static ActionButton button(String label, String command) {
        return button(Component.literal(label), Component.empty(), command);
    }

    static ActionButton button(Component label, Component tooltip, String command) {
        return new ActionButton(new CommonButtonData(label, tooltip.equals(Component.empty()) ? Optional.empty() : Optional.of(tooltip), 145),
            Optional.of(new StaticAction(new ClickEvent.RunCommand(command))));
    }

    static int show(ServerPlayer player, String title, Component body, List<ActionButton> buttons) {
        return show(player, title, body, buttons, List.of(), 2);
    }

    static int show(ServerPlayer player, String title, Component body, List<ActionButton> buttons, List<Input> inputs, int columns) {
        var common = new CommonDialogData(text(title, ChatFormatting.AQUA), Optional.empty(), true, false, DialogAction.CLOSE,
            List.of(new PlainMessage(body, 294)), inputs);
        var close = new ActionButton(new CommonButtonData(Component.literal("关闭"), 145), Optional.empty());
        if (columns == 3) buttons = buttons.stream().map(action -> new ActionButton(
            new CommonButtonData(action.button().label(), action.button().tooltip(), 96), action.action())).toList();
        player.openDialog(Holder.direct(new MultiActionDialog(common, buttons, Optional.of(close), columns)));
        return 1;
    }
}
