package com.otto.djgun;

import static com.otto.djgun.SelectorMenu.button;
import static com.otto.djgun.SelectorMenu.input;
import static com.otto.djgun.SelectorMenu.show;
import static com.otto.djgun.SelectorMenu.submit;
import static com.otto.djgun.SelectorMenu.text;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.input.BooleanInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRule;

record RuleMenu(ServerPlayer player, String origin) {
    private static final List<String> MODES = List.of("关闭", "对换", "重洗");
    private static final List<Group> GROUPS = List.of(
        new Group("display", "动画与提示", List.of(
            new Setting("animation_redirect", "骨骼动画映射", "优先匹配模型骨骼，无法匹配时使用动作映射。"),
            new Setting("mute_ai_ambient_sounds", "静音环境叫声", "只关闭 AI 来源的随机叫声，保留动作音效和宿主声音。"),
            new Setting("show_ai_names", "显示 AI 名称", "在实体头顶显示借用的 AI 名称。"),
            new Setting("show_ai_interrupt_messages", "中止提醒", "AI 异常中止时在聊天栏提醒附近玩家。"))),
        new Group("objects", "投射物与掉落物", List.of(
            new Setting("projectile_steering_only", "投射物仅转向", "AI 只控制方向，速度由投射物自身决定。"),
            new Setting("skip_spawned_object_ai", "跳过衍生物", "投掷物或掉落物的 AI 再次产生投掷物或掉落物时，跳过新实体的自动分配。"),
            new Setting("projectile_ai_seconds", "投掷物秒数", "投掷物（含末影之眼）使用 AI 的秒数。0 表示不限时。"),
            new Setting("dropped_item_ai_seconds", "掉落物秒数", "掉落物使用 AI 的秒数。0 表示不限时。"))),
        new Group("random", "随机分配", List.of(
            new Setting("random_mode", "随机模式", "对换：类型间配对互换。重洗：从来源池随机抽取。关闭将恢复自动分配的实体。"),
            new Setting("reroll_days", "重抽间隔（天）", "每隔多少个游戏日重新抽取。0 表示关闭，随机模式关闭时不执行。"),
            new Setting("include_no_ai", "包含无 AI 实体", "允许没有原生 AI 的实体参与随机分配。"),
            new Setting("split_items", "按物品抽取", "掉落物按物品 ID 分开抽取，需开启包含无 AI 实体。"),
            new Setting("per_entity", "按个体抽取", "每个实体独立抽取，而不是同类型共用一个来源。"))),
        new Group("combat", "伤害与仇恨", List.of(
            new Setting("minimum_attack_damage", "最低攻击伤害", "借用 AI 读取攻击伤害属性时的下限。设为 0 可保留零伤害。"),
            new Setting("random_aggro_chance", "随机仇恨（%）", "主动选择附近攻击目标的概率，包含原生 AI。0 表示关闭。"))));

    private record Group(String id, String title, List<Setting> settings) {}

    private record Setting(String id, String label, String hint) {
        GameRule<?> rule() {
            return BuiltInRegistries.GAME_RULE.getOptional(Identifier.fromNamespaceAndPath(AISwap.MODID, id)).orElseThrow();
        }

        String display(Object value) {
            if (value instanceof Boolean enabled) return enabled ? "开" : "关";
            return id.equals("random_mode") ? MODES.get((Integer) value) : value.toString();
        }
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("settings").requires(source -> source.getEntity() instanceof ServerPlayer)
            .executes(ctx -> new RuleMenu(ctx.getSource().getPlayerOrException(), "nearby").home())
            .then(Commands.argument("origin", StringArgumentType.word())
                .executes(ctx -> menu(ctx).home())
                .then(Commands.argument("screen", StringArgumentType.word())
                    .executes(ctx -> menu(ctx).open(StringArgumentType.getString(ctx, "screen"), null))
                    .then(Commands.argument("value", StringArgumentType.greedyString()).executes(ctx ->
                        menu(ctx).open(StringArgumentType.getString(ctx, "screen"), StringArgumentType.getString(ctx, "value"))))));
    }

    private static RuleMenu menu(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String origin = StringArgumentType.getString(ctx, "origin");
        if (!origin.matches("(replace|overlay)[.][0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) origin = "nearby";
        return new RuleMenu(ctx.getSource().getPlayerOrException(), origin);
    }

    private String path() {
        return "/aiswap settings " + origin;
    }

    private int home() {
        var buttons = new ArrayList<ActionButton>();
        for (var group : GROUPS) {
            var preview = Component.empty();
            for (var setting : group.settings) {
                if (!preview.getSiblings().isEmpty()) preview.append("\n");
                preview.append(setting.label + "：" + setting.display(player.level().getServer().getGameRules().get(setting.rule())));
            }
            buttons.add(button(Component.literal(group.title + "  >"), preview, path() + " " + group.id));
        }
        buttons.add(button("黑名单与覆盖  >", path() + " limits"));
        buttons.add(button("批量叠加规则  >", path() + " overlay"));
        if (!origin.equals("nearby")) {
            String select = origin.startsWith("overlay.") ? "/aiswap overlay select " : "/aiswap select ";
            buttons.add(button("< 返回当前实体", select + origin.substring(origin.indexOf('.') + 1)));
        }
        buttons.add(button("< 附近实体", "/aiswap nearby"));
        var body = text("这里的改动对所有维度生效，并随世界保存。", ChatFormatting.GOLD)
            .append(Component.literal("\n悬停分类可预览当前值。").withStyle(ChatFormatting.WHITE));
        return show(player, "AI 选择器 · 世界规则", body, buttons);
    }

    private int open(String screen, String value) {
        for (var group : GROUPS) {
            if (group.id.equals(screen)) return section(group);
            for (var setting : group.settings) {
                if (!setting.id.equals(screen)) continue;
                if (value == null) return edit(group, setting, false);
                if (!save(setting.rule(), value.replaceFirst("^value=", "").strip())) return edit(group, setting, true);
                return section(group);
            }
        }
        return switch (screen) {
            case "reroll" -> show(player, "确认重新抽取？", text("将为整个世界重新抽取随机 AI。若随机模式已关闭，会同时开启重洗模式。", ChatFormatting.YELLOW),
                List.of(button("确认重抽", "/aiswap rule reroll"), button("取消", path() + " random")));
            case "limits", "overlay" -> advanced(screen.equals("overlay"));
            default -> home();
        };
    }

    private <T> boolean save(GameRule<T> rule, String value) {
        var parsed = rule.deserialize(value).result();
        if (parsed.isEmpty()) return false;
        var server = player.level().getServer();
        server.getGameRules().set(rule, parsed.get(), server);
        return true;
    }

    private int section(Group group) {
        var buttons = new ArrayList<ActionButton>();
        var rules = player.level().getServer().getGameRules();
        for (var setting : group.settings) {
            var rule = setting.rule();
            var value = rules.get(rule);
            String link = path() + " " + setting.id;
            var color = ChatFormatting.AQUA;
            if (value instanceof Boolean enabled) {
                link += " " + !enabled;
                color = enabled ? ChatFormatting.GREEN : ChatFormatting.GRAY;
            }
            var label = Component.literal(setting.label + "：").append(text(setting.display(value), color));
            var hint = Component.literal(setting.hint).append(text("\n默认：" + setting.display(rule.defaultValue()), ChatFormatting.GRAY));
            buttons.add(button(label, hint, link));
        }
        if (group.id.equals("random")) buttons.add(button("立即重抽…", path() + " reroll"));
        buttons.add(button("< 世界规则", path()));
        return show(player, "世界规则 · " + group.title, Component.literal("点击开关立即切换，点击数值或模式编辑。\n悬停查看用途和默认值。"), buttons);
    }

    private int edit(Group group, Setting setting, boolean invalid) {
        var rule = setting.rule();
        var value = player.level().getServer().getGameRules().get(rule);
        String link = path() + " " + setting.id + " ";
        var body = Component.literal(setting.hint).append("\n当前：" + setting.display(value) + "  ·  默认：" + setting.display(rule.defaultValue()));
        var inputs = new ArrayList<Input>();
        var buttons = new ArrayList<ActionButton>();
        if (setting.id.equals("random_mode")) {
            for (int mode = 0; mode < MODES.size(); mode++) {
                buttons.add(button(MODES.get(mode) + (value.equals(mode) ? " ✓" : ""), link + mode));
            }
        } else if (rule.argument() instanceof IntegerArgumentType range) {
            if (invalid) body.append(text("\n数值无效，未保存。", ChatFormatting.RED));
            inputs.add(input("value", "整数 · " + range.getMinimum() + " 至 " + range.getMaximum(), value.toString(), 10));
            buttons.add(submit(text("保存", ChatFormatting.GREEN), link + "value=$(value)"));
            buttons.add(button("恢复默认值", link + rule.defaultValue()));
        }
        buttons.add(button("< 返回", path() + " " + group.id));
        return show(player, "世界规则 · " + setting.label, body, buttons, inputs, 2);
    }

    private int advanced(boolean overlay) {
        var inputs = new ArrayList<Input>();
        var buttons = new ArrayList<ActionButton>();
        inputs.add(input("target", overlay ? "匹配条件 · 例如 category:monster" : "实体 ID · 例如 minecraft:cow", "", 80));
        inputs.add(input("source", "AI 来源 ID · 例如 minecraft:bat", "", 80));
        var body = Component.literal("操作结果会显示在聊天栏。\n");
        if (overlay) {
            body.append("条件支持实体 ID、类别、*mob 或通配符，无需引号。\n移除时请填写来源 ID；设置目标权威也可填 native 或 none。");
            inputs.add(new Input("move", new BooleanInput(Component.literal("允许移动"), true, "true", "false")));
            inputs.add(new Input("face", new BooleanInput(Component.literal("允许转向"), true, "true", "false")));
            String prefix = "/aiswap rule overlay ";
            String target = " \"$(target)\" ";
            buttons.add(submit(Component.literal("添加或更新来源"), prefix + "add" + target + "$(source) $(move) $(face)"));
            buttons.add(submit(Component.literal("设置目标权威"), prefix + "target" + target + "$(source)"));
            buttons.add(submit(Component.literal("保留原生 AI"), prefix + "native" + target + "true $(move) $(face)"));
            buttons.add(submit(Component.literal("禁用原生 AI"), prefix + "native" + target + "false"));
            buttons.add(submit(Component.literal("移除指定来源"), prefix + "removeSource" + target + "$(source)"));
            buttons.add(button("查看全部叠加规则", prefix + "list"));
        } else {
            body.append("黑名单只需填写对应的 ID。设置覆盖需填写两项，实体可填 *mob 或 *。移除覆盖只需填写实体。");
            for (boolean entity : List.of(true, false)) {
                String label = entity ? "实体黑名单" : "AI 黑名单";
                String prefix = entity ? "/aiswap rule entityBlacklist " : "/aiswap rule aiBlacklist ";
                String key = entity ? " $(target)" : " $(source)";
                buttons.add(submit(Component.literal("加入" + label), prefix + "add" + key));
                buttons.add(submit(Component.literal("移出" + label), prefix + "remove" + key));
            }
            buttons.add(submit(Component.literal("设置覆盖"), "/aiswap rule override set $(target) $(source)"));
            buttons.add(submit(Component.literal("移除覆盖"), "/aiswap rule override remove $(target)"));
            buttons.add(button("查看实体黑名单", "/aiswap rule entityBlacklist list"));
            buttons.add(button("查看 AI 黑名单", "/aiswap rule aiBlacklist list"));
            buttons.add(button("查看覆盖规则", "/aiswap rule override list"));
        }
        buttons.add(button("< 世界规则", path()));
        return show(player, overlay ? "批量叠加规则" : "随机分配 · 黑名单与覆盖", body, buttons, inputs, 2);
    }
}
