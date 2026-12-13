package com.otto.djgun;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

final class OverlayRules extends SavedData {
    static final String MANUAL = "";
    static final String EXPIRED = "!";
    private static final String CATEGORY = "category:";
    private record Rule(List<OverlaySource> sources, OverlayNative nativeAi, String authority) {
        private static final Rule EMPTY = new Rule(List.of(), OverlayNative.DEFAULT, OverlayTargets.NONE);
        private static final Codec<Rule> CURRENT = RecordCodecBuilder.create(instance -> instance.group(
            OverlaySource.CODEC.listOf().fieldOf("sources").forGetter(Rule::sources),
            OverlayNative.CODEC.optionalFieldOf("native_ai", OverlayNative.DEFAULT).forGetter(Rule::nativeAi),
            Codec.STRING.optionalFieldOf("target_authority", OverlayTargets.NONE).forGetter(Rule::authority)
        ).apply(instance, Rule::new));
        private static final Codec<Rule> CODEC = Codec.either(CURRENT, OverlaySource.CODEC.listOf())
            .xmap(data -> data.map(rule -> rule, sources -> new Rule(sources, OverlayNative.DEFAULT, OverlayTargets.NONE)), Either::left);
    }

    private static final SavedDataType<OverlayRules> TYPE = EntityHosts.overlayRuleData(
        () -> new OverlayRules(Map.of()),
        Codec.unboundedMap(Codec.STRING, Rule.CODEC).xmap(OverlayRules::new, rules -> rules.entries));
    private static final OverlayRules EMPTY = new OverlayRules(Map.of());

    private final Map<String, Rule> entries;
    private List<String> ranked;

    private OverlayRules(Map<String, Rule> entries) {
        this.entries = new TreeMap<>(entries);
        rank();
    }

    static OverlayRules load(MinecraftServer server) {
        var overworld = server.overworld();
        if (overworld == null) return EMPTY;
        var rules = overworld.getDataStorage().get(TYPE);
        return rules == null ? EMPTY : rules;
    }

    boolean hasRules() {
        return !ranked.isEmpty();
    }

    static OverlayNative inheritedNative(Entity host) {
        var key = EntityHosts.overlayRuleAssignment(host);
        if (key == null || MANUAL.equals(key) || EXPIRED.equals(key)
            || !(host instanceof Mob) || !(host.level() instanceof ServerLevel level)) return OverlayNative.DEFAULT;
        return load(level.getServer()).entries.getOrDefault(key, Rule.EMPTY).nativeAi();
    }

    static String inheritedAuthority(Entity host) {
        var key = EntityHosts.overlayRuleAssignment(host);
        if (key == null || MANUAL.equals(key) || EXPIRED.equals(key) || !(host.level() instanceof ServerLevel level)) {
            return OverlayTargets.NONE;
        }
        return load(level.getServer()).entries.getOrDefault(key, Rule.EMPTY).authority();
    }

    static void makeManual(Entity host) {
        var inherited = inheritedNative(host);
        if (host instanceof Mob mob && !inherited.equals(OverlayNative.DEFAULT)) {
            EntityHosts.setNativeOverlay(mob, EntityHosts.nativeOverlay(mob));
        }
        if (!OverlayTargets.NONE.equals(inheritedAuthority(host))) {
            EntityHosts.setTargetAuthority(host, EntityHosts.targetAuthority(host));
        }
        EntityHosts.setOverlayRuleAssignment(host, MANUAL);
    }

    private void rank() {
        ranked = entries.keySet().stream().filter(key -> !entries.get(key).sources().isEmpty())
            .sorted(Comparator.<String>comparingInt(OverlayRules::priority).reversed()
                .thenComparing(Comparator.comparingInt(OverlayRules::literalLength).reversed())
                .thenComparing(Comparator.naturalOrder())).toList();
    }

    private static int priority(String key) {
        if (key.equals("*")) return 0;
        if (key.equals("*mob")) return 1;
        if (key.startsWith(CATEGORY)) return 2;
        return key.indexOf('*') >= 0 ? 3 : 4;
    }

    private static int literalLength(String key) {
        return key.replace("*", "").length();
    }

    boolean reconcile(Entity host) {
        var assignment = EntityHosts.overlayRuleAssignment(host);
        if (MANUAL.equals(assignment) || EXPIRED.equals(assignment)) return false;
        if (assignment == null && !hasRules()) return false;
        if (assignment == null && (EntityHosts.hasOverlays(host) || RandomAI.isSuppressed(host)
            || EntityHosts.current(host) != null && !RandomAI.isAutomatic(host))) return false;
        if (assignment == null && host instanceof Mob mob && mob.isNoAi()) return false;

        String key = ranked.stream().filter(pattern -> matches(pattern, host)).findFirst().orElse(null);
        if (key == null) {
            if (assignment != null) {
                EntityHosts.setOverlays(host, List.of());
                EntityHosts.setOverlayRuleAssignment(host, null);
            }
            return false;
        }
        EntityHosts.setOverlayRuleAssignment(host, key);
        EntityHosts.setOverlays(host, entries.get(key).sources());
        return true;
    }

    private static boolean matches(String key, Entity host) {
        if (key.equals("*")) return true;
        if (key.equals("*mob")) return host instanceof Mob;
        if (key.startsWith(CATEGORY)) return key.substring(CATEGORY.length()).equals(host.getType().getCategory().getName());
        return globMatches(key, EntityType.getKey(host.getType()).toString());
    }

    private static boolean globMatches(String pattern, String id) {
        int position = 0;
        int index = 0;
        int star = -1;
        int consumed = 0;
        while (position < id.length()) {
            if (index < pattern.length() && pattern.charAt(index) == '*') {
                star = index++;
                consumed = position;
            } else if (index < pattern.length() && pattern.charAt(index) == id.charAt(position)) {
                index++;
                position++;
            } else if (star >= 0) {
                index = star + 1;
                position = ++consumed;
            } else {
                return false;
            }
        }
        while (index < pattern.length() && pattern.charAt(index) == '*') index++;
        return index == pattern.length();
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("overlay").executes(ctx -> list(ctx.getSource()))
            .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
            .then(targets("add", (target, pattern) -> target.then(sourceArgument()
                .executes(ctx -> add(ctx, pattern.read(ctx), true, true))
                .then(Commands.argument("movement", BoolArgumentType.bool())
                    .executes(ctx -> add(ctx, pattern.read(ctx), BoolArgumentType.getBool(ctx, "movement"), true))
                    .then(Commands.argument("facing", BoolArgumentType.bool()).executes(ctx -> add(ctx, pattern.read(ctx),
                        BoolArgumentType.getBool(ctx, "movement"), BoolArgumentType.getBool(ctx, "facing"))))))))
            .then(targets("native", (target, pattern) -> target.then(Commands.argument("enabled", BoolArgumentType.bool())
                .executes(ctx -> nativeSettings(ctx, pattern.read(ctx), null, null))
                .then(Commands.argument("movement", BoolArgumentType.bool())
                    .executes(ctx -> nativeSettings(ctx, pattern.read(ctx), BoolArgumentType.getBool(ctx, "movement"), null))
                    .then(Commands.argument("facing", BoolArgumentType.bool()).executes(ctx -> nativeSettings(ctx, pattern.read(ctx),
                        BoolArgumentType.getBool(ctx, "movement"), BoolArgumentType.getBool(ctx, "facing"))))))))
            .then(targets("target", (target, pattern) -> OverlayTargets.options(target,
                (ctx, choice) -> setAuthority(ctx.getSource(), pattern.read(ctx), choice))))
            .then(targets("removeSource", (target, pattern) -> target.then(sourceArgument()
                .executes(ctx -> remove(ctx, pattern.read(ctx), IdentifierArgument.getId(ctx, "source"))))))
            .then(targets("remove", (target, pattern) -> target.executes(ctx -> remove(ctx, pattern.read(ctx), null))
                .then(sourceArgument().executes(ctx -> remove(ctx, pattern.read(ctx), IdentifierArgument.getId(ctx, "source"))))));
    }

    @FunctionalInterface
    private interface Target {
        String read(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> targets(String name,
        BiConsumer<ArgumentBuilder<CommandSourceStack, ?>, Target> configure) {
        var command = Commands.literal(name);
        var type = Commands.argument("entity", IdentifierArgument.id()).suggests((ctx, builder) ->
            SharedSuggestionProvider.suggestResource(BuiltInRegistries.ENTITY_TYPE.keySet(), builder));
        configure.accept(type, ctx -> IdentifierArgument.getId(ctx, "entity").toString());
        var pattern = Commands.argument("pattern", StringArgumentType.string());
        configure.accept(pattern, ctx -> StringArgumentType.getString(ctx, "pattern"));
        command.then(type).then(pattern);
        for (String wildcard : List.of("*mob", "*")) {
            var literal = Commands.literal(wildcard);
            configure.accept(literal, ctx -> wildcard);
            command.then(literal);
        }
        return command;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> sourceArgument() {
        return Commands.argument("source", IdentifierArgument.id()).suggests((ctx, builder) ->
            SharedSuggestionProvider.suggestResource(MobCatalog.types(ctx.getSource().getLevel()).stream().map(EntityType::getKey), builder));
    }

    private static String normalized(String input) {
        if (input.equals("*") || input.equals("*mob")) return input;
        String key = input.contains(":") ? input : "minecraft:" + input;
        if (key.startsWith(CATEGORY)) {
            return Arrays.stream(MobCategory.values()).anyMatch(category -> key.equals(CATEGORY + category.getName())) ? key : null;
        }
        return Identifier.tryParse(key.replace('*', 'x')) == null ? null : key;
    }

    private static int add(CommandContext<CommandSourceStack> ctx, String input, boolean movement, boolean facing)
        throws CommandSyntaxException {
        var source = ctx.getSource();
        var key = normalized(input);
        if (!validTarget(key)) {
            return failure(source, "找不到匹配类型或类别 · " + input);
        }
        var id = IdentifierArgument.getId(ctx, "source");
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null || !MobCatalog.types(source.getLevel()).contains(type)) return failure(source, "找不到 AI 来源 · " + id);

        var rules = source.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        var rule = rules.entries.getOrDefault(key, Rule.EMPTY);
        var entries = new ArrayList<>(rule.sources());
        var setting = new OverlaySource(id, movement, facing, Optional.empty());
        var existing = entries.stream().filter(entry -> entry.id().equals(id)).findFirst();
        if (existing.isPresent()) entries.set(entries.indexOf(existing.get()), setting);
        else entries.add(setting);
        rules.entries.put(key, new Rule(List.copyOf(entries), rule.nativeAi(), rule.authority()));
        return rules.changed(source, key + " · " + format(setting));
    }

    private static boolean validTarget(String key) {
        return key != null && (priority(key) != 4 || BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(key)));
    }

    private static int nativeSettings(CommandContext<CommandSourceStack> ctx, String input, Boolean movement, Boolean facing) {
        var source = ctx.getSource();
        var key = normalized(input);
        if (!validTarget(key)) return failure(source, "找不到匹配类型或类别 · " + input);
        var rules = source.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        var rule = rules.entries.getOrDefault(key, Rule.EMPTY);
        var settings = rule.nativeAi().withSettings(BoolArgumentType.getBool(ctx, "enabled"), movement, facing);
        rules.entries.put(key, new Rule(rule.sources(), settings, rule.authority()));
        return rules.changed(source, key + " · " + formatNative(settings));
    }

    private static int setAuthority(CommandSourceStack source, String input, String choice) {
        var key = normalized(input);
        var rules = load(source.getServer());
        var rule = key == null ? null : rules.entries.get(key);
        if (rule == null || rule.sources().isEmpty()) return failure(source, "请先添加叠加来源 · " + input);
        if (OverlayTargets.NATIVE.equals(choice) && !rule.nativeAi().enabled()) {
            return failure(source, "请先开启此规则的保留原生 AI。");
        }
        if (!OverlayTargets.NATIVE.equals(choice) && !OverlayTargets.NONE.equals(choice)
            && rule.sources().stream().noneMatch(entry -> entry.id().toString().equals(choice) && OverlayTargets.canLead(entry.id()))) {
            return failure(source, "请选择此规则内能提供攻击目标的叠加来源。");
        }
        rules.entries.put(key, new Rule(rule.sources(), rule.nativeAi(), choice));
        return rules.changed(source, key + " · 攻击目标权威 " + choice);
    }

    private static int remove(CommandContext<CommandSourceStack> ctx, String input, Identifier id) {
        var source = ctx.getSource();
        var rules = load(source.getServer());
        var key = normalized(input);
        var rule = key == null ? null : rules.entries.get(key);
        if (rule == null) return failure(source, "找不到叠加规则 · " + input);
        if (id == null) rules.entries.remove(key);
        else {
            var entries = rule.sources();
            var remaining = entries.stream().filter(entry -> !entry.id().equals(id)).toList();
            if (remaining.size() == entries.size()) return failure(source, "该规则下找不到 AI 来源 · " + id);
            if (remaining.isEmpty()) rules.entries.remove(key);
            else rules.entries.put(key, new Rule(remaining, rule.nativeAi(),
                id.toString().equals(rule.authority()) ? OverlayTargets.NONE : rule.authority()));
        }
        return rules.changed(source, "已移除 · " + key + (id == null ? "" : " · " + id));
    }

    private static int list(CommandSourceStack source) {
        var rules = load(source.getServer());
        var message = Component.literal("叠加 AI 规则 · " + rules.entries.size());
        rules.entries.forEach((target, rule) -> {
            var sources = rule.sources().isEmpty() ? "待添加来源" : String.join(", ", rule.sources().stream().map(OverlayRules::format).toList());
            message.append("\n" + target + " → " + sources + " · " + formatNative(rule.nativeAi())
                + " · 攻击目标权威 " + rule.authority());
        });
        source.sendSuccess(() -> message, false);
        return rules.entries.size();
    }

    private static String formatNative(OverlayNative settings) {
        return "保留原生 AI " + (settings.enabled() ? "开" : "关") + "（移动 " + (settings.movement() ? "开" : "关")
            + "，朝向 " + (settings.facing() ? "开" : "关") + "）";
    }

    private static String format(OverlaySource setting) {
        return setting.id() + "（移动 " + (setting.movement() ? "开" : "关") + "，朝向 " + (setting.facing() ? "开" : "关") + "）";
    }

    private int changed(CommandSourceStack source, String message) {
        rank();
        setDirty();
        RandomAI.rulesChanged(source.getServer());
        source.sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    private static int failure(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }
}
