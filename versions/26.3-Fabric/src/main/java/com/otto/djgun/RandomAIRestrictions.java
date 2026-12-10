package com.otto.djgun;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otto.djgun.common.RandomAssignments.Overrides;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

final class RandomAIRestrictions extends SavedData {
    private static final String ALL_ENTITIES = "*";
    private static final String ALL_MOBS = "*mob";

    private static final Codec<RandomAIRestrictions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Identifier.CODEC.listOf().optionalFieldOf("entity_blacklist", List.of())
            .forGetter(rules -> List.copyOf(rules.entityBlacklist)),
        Identifier.CODEC.listOf().optionalFieldOf("ai_blacklist", List.of())
            .forGetter(rules -> List.copyOf(rules.aiBlacklist)),
        Codec.unboundedMap(Identifier.CODEC, Identifier.CODEC).optionalFieldOf("overrides", Map.of())
            .forGetter(rules -> rules.overrides),
        Codec.unboundedMap(Codec.STRING, Identifier.CODEC).optionalFieldOf("wildcard_overrides", Map.of())
            .forGetter(rules -> rules.wildcardOverrides)
    ).apply(instance, RandomAIRestrictions::new));
    private static final SavedDataType<RandomAIRestrictions> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(AISwap.MODID, "random_ai_restrictions"), RandomAIRestrictions::new, CODEC, null);
    private static final RandomAIRestrictions EMPTY = new RandomAIRestrictions();

    private final Set<Identifier> entityBlacklist;
    private final Set<Identifier> aiBlacklist;
    private final Map<Identifier, Identifier> overrides;
    private final Map<String, Identifier> wildcardOverrides;

    private RandomAIRestrictions() {
        this(List.of(), List.of(), Map.of(), Map.of());
    }

    private RandomAIRestrictions(List<Identifier> entityBlacklist, List<Identifier> aiBlacklist,
                                 Map<Identifier, Identifier> overrides, Map<String, Identifier> wildcardOverrides) {
        this.entityBlacklist = new TreeSet<>(entityBlacklist);
        this.aiBlacklist = new TreeSet<>(aiBlacklist);
        this.overrides = new TreeMap<>(overrides);
        this.wildcardOverrides = new TreeMap<>(wildcardOverrides);
    }

    static RandomAIRestrictions load(MinecraftServer server) {
        var saved = server.overworld().getDataStorage().get(TYPE);
        return saved == null ? EMPTY : saved;
    }

    Set<Identifier> blockedEntities() {
        return Set.copyOf(entityBlacklist);
    }

    Set<Identifier> blockedSources() {
        return Set.copyOf(aiBlacklist);
    }

    Overrides<Identifier> overrides() {
        return new Overrides<>(Map.copyOf(overrides), wildcardOverrides.get(ALL_MOBS), wildcardOverrides.get(ALL_ENTITIES));
    }

    enum Blacklist {
        ENTITY("entityBlacklist"), AI("aiBlacklist");

        final String name;

        Blacklist(String name) {
            this.name = name;
        }

        Set<Identifier> entries(RandomAIRestrictions rules) {
            return this == ENTITY ? rules.entityBlacklist : rules.aiBlacklist;
        }

        Stream<Identifier> candidates(CommandSourceStack source) {
            return this == ENTITY ? BuiltInRegistries.ENTITY_TYPE.keySet().stream() : aiSources(source);
        }
    }

    static LiteralArgumentBuilder<CommandSourceStack> blacklistCommand(Blacklist list) {
        return Commands.literal(list.name)
            .executes(ctx -> showBlacklist(ctx.getSource(), list))
            .then(Commands.literal("list").executes(ctx -> showBlacklist(ctx.getSource(), list)))
            .then(Commands.literal("add")
                .then(Commands.argument("id", IdentifierArgument.id())
                    .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(list.candidates(ctx.getSource()), builder))
                    .executes(ctx -> addToBlacklist(ctx.getSource(), list, IdentifierArgument.getId(ctx, "id")))))
            .then(Commands.literal("remove")
                .then(Commands.argument("id", IdentifierArgument.id())
                    .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                        list.entries(load(ctx.getSource().getServer())), builder))
                    .executes(ctx -> removeFromBlacklist(ctx.getSource(), list, IdentifierArgument.getId(ctx, "id")))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> overrideCommand() {
        var set = Commands.literal("set").then(Commands.argument("entity", IdentifierArgument.id())
            .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.ENTITY_TYPE.keySet(), builder))
            .then(overrideSourceArgument().executes(ctx -> {
                var entity = IdentifierArgument.getId(ctx, "entity");
                if (!BuiltInRegistries.ENTITY_TYPE.containsKey(entity)) return unknown(ctx.getSource(), Blacklist.ENTITY, entity);
                return setOverride(ctx.getSource(), entity, IdentifierArgument.getId(ctx, "source"), rules -> rules.overrides);
            })));
        var remove = Commands.literal("remove").then(Commands.argument("entity", IdentifierArgument.id())
            .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                load(ctx.getSource().getServer()).overrides.keySet(), builder))
            .executes(ctx -> removeOverride(ctx.getSource(), IdentifierArgument.getId(ctx, "entity"), rules -> rules.overrides)));
        for (String wildcard : List.of(ALL_ENTITIES, ALL_MOBS)) {
            set.then(Commands.literal(wildcard).then(overrideSourceArgument().executes(ctx ->
                setOverride(ctx.getSource(), wildcard, IdentifierArgument.getId(ctx, "source"), rules -> rules.wildcardOverrides))));
            remove.then(Commands.literal(wildcard).executes(ctx ->
                removeOverride(ctx.getSource(), wildcard, rules -> rules.wildcardOverrides)));
        }
        return Commands.literal("override")
            .executes(ctx -> showOverrides(ctx.getSource()))
            .then(Commands.literal("list").executes(ctx -> showOverrides(ctx.getSource())))
            .then(set)
            .then(remove);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> overrideSourceArgument() {
        return Commands.argument("source", IdentifierArgument.id())
            .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(aiSources(ctx.getSource()), builder));
    }

    private static Stream<Identifier> aiSources(CommandSourceStack source) {
        return MobCatalog.types(source.getServer().overworld()).stream().map(EntityType::getKey);
    }

    private static int addToBlacklist(CommandSourceStack source, Blacklist list, Identifier id) {
        boolean known = list == Blacklist.ENTITY ? BuiltInRegistries.ENTITY_TYPE.containsKey(id)
            : aiSources(source).anyMatch(id::equals);
        if (!known) return unknown(source, list, id);

        var rules = edit(source);
        if (!list.entries(rules).add(id)) {
            source.sendFailure(Component.translatable("commands.aiswap.restrictions.already_listed", list.name, id.toString()));
            return 0;
        }
        return rules.changed(source, "commands.aiswap.restrictions.added", list.name, id.toString());
    }

    private static int removeFromBlacklist(CommandSourceStack source, Blacklist list, Identifier id) {
        var rules = load(source.getServer());
        if (!list.entries(rules).remove(id)) return missing(source, list.name, id.toString());
        return rules.changed(source, "commands.aiswap.restrictions.removed", list.name, id.toString());
    }

    private static <K> int setOverride(CommandSourceStack source, K target, Identifier ai,
                                       Function<RandomAIRestrictions, Map<K, Identifier>> entries) {
        if (aiSources(source).noneMatch(ai::equals)) return unknown(source, Blacklist.AI, ai);

        var rules = edit(source);
        if (ai.equals(entries.apply(rules).put(target, ai))) {
            source.sendSuccess(() -> Component.translatable("commands.aiswap.restrictions.override_set",
                target.toString(), ai.toString()), false);
            return 1;
        }
        return rules.changed(source, "commands.aiswap.restrictions.override_set", target.toString(), ai.toString());
    }

    private static <K> int removeOverride(CommandSourceStack source, K target,
                                          Function<RandomAIRestrictions, Map<K, Identifier>> entries) {
        var rules = load(source.getServer());
        if (entries.apply(rules).remove(target) == null) return missing(source, "override", target.toString());
        return rules.changed(source, "commands.aiswap.restrictions.removed", "override", target.toString());
    }

    private static int showBlacklist(CommandSourceStack source, Blacklist list) {
        var entries = list.entries(load(source.getServer())).stream().map(Identifier::toString).toList();
        return showList(source, list.name, entries);
    }

    private static int showOverrides(CommandSourceStack source) {
        var rules = load(source.getServer());
        var entries = Stream.concat(rules.wildcardOverrides.entrySet().stream(), rules.overrides.entrySet().stream())
            .map(entry -> entry.getKey() + " → " + entry.getValue()).toList();
        return showList(source, "override", entries);
    }

    private static int showList(CommandSourceStack source, String name, List<String> entries) {
        source.sendSuccess(() -> Component.literal(name + " = [" + String.join(", ", entries) + "]"), false);
        return entries.size();
    }

    private static int unknown(CommandSourceStack source, Blacklist kind, Identifier id) {
        String key = kind == Blacklist.ENTITY ? "commands.aiswap.restrictions.unknown_entity"
            : "commands.aiswap.restrictions.unknown_ai";
        source.sendFailure(Component.translatable(key, id.toString()));
        return 0;
    }

    private static int missing(CommandSourceStack source, String name, String id) {
        source.sendFailure(Component.translatable("commands.aiswap.restrictions.missing", name, id));
        return 0;
    }

    private static RandomAIRestrictions edit(CommandSourceStack source) {
        return source.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    private int changed(CommandSourceStack source, String key, String first, String second) {
        setDirty();
        RandomAI.rulesChanged(source.getServer());
        source.sendSuccess(() -> Component.translatable(key, first, second), true);
        return 1;
    }
}
