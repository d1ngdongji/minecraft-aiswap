package com.otto.djgun;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.otto.djgun.common.RandomAssignments.RandomMode;
import com.otto.djgun.common.RandomAssignments.RandomSettings;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.resources.Identifier;

public final class AISwapRules {
    private static final GameRule<Boolean> ANIMATION_REDIRECT = booleanRule("animation_redirect", true);
    private static final GameRule<Boolean> MUTE_AI_AMBIENT_SOUNDS = booleanRule("mute_ai_ambient_sounds", true);
    private static final GameRule<Boolean> SHOW_AI_NAMES = booleanRule("show_ai_names", false);
    private static final GameRule<Boolean> SHOW_AI_INTERRUPT_MESSAGES = booleanRule("show_ai_interrupt_messages", false);
    private static final GameRule<Integer> MINIMUM_ATTACK_DAMAGE = integerRule("minimum_attack_damage", 2048, 1);
    private static final GameRule<Boolean> PROJECTILE_STEERING_ONLY = booleanRule("projectile_steering_only", true);
    private static final GameRule<Integer> PROJECTILE_AI_SECONDS = integerRule("projectile_ai_seconds", Integer.MAX_VALUE, 10);
    private static final GameRule<Integer> DROPPED_ITEM_AI_SECONDS = integerRule("dropped_item_ai_seconds", Integer.MAX_VALUE, 10);
    private static final GameRule<Boolean> SKIP_SPAWNED_OBJECT_AI = booleanRule("skip_spawned_object_ai", true);
    private static final GameRule<Integer> RANDOM_MODE = integerRule("random_mode", 2, 0);
    private static final GameRule<Integer> REROLL_DAYS = integerRule("reroll_days", Integer.MAX_VALUE, 0);
    private static final GameRule<Boolean> INCLUDE_NO_AI = booleanRule("include_no_ai", false);
    private static final GameRule<Boolean> SPLIT_ITEMS = booleanRule("split_items", false);
    private static final GameRule<Boolean> PER_ENTITY = booleanRule("per_entity", false);
    private static final GameRule<Integer> RANDOM_AGGRO_CHANCE = integerRule("random_aggro_chance", 100, 0);

    private AISwapRules() {}

    static void register() {
        for (var rule : new GameRule<?>[]{ANIMATION_REDIRECT, SHOW_AI_NAMES, RANDOM_MODE, REROLL_DAYS, INCLUDE_NO_AI, SPLIT_ITEMS, PER_ENTITY}) {
            registerCallback(rule);
        }
    }

    private static <T> void registerCallback(GameRule<T> rule) {
        GameRuleEvents.changeCallback(rule).register((value, server) -> onRuleChanged(server, rule, value));
    }

    static RandomSettings randomSettings(GameRules rules) {
        return new RandomSettings(randomMode(rules), rules.get(INCLUDE_NO_AI), rules.get(SPLIT_ITEMS), rules.get(PER_ENTITY));
    }

    static GameRule<Boolean> animationRedirect() {
        return ANIMATION_REDIRECT;
    }

    static boolean muteAiAmbientSounds(GameRules rules) {
        return rules.get(MUTE_AI_AMBIENT_SOUNDS);
    }

    static boolean showAiNames(GameRules rules) {
        return rules.get(SHOW_AI_NAMES);
    }

    public static boolean showAiInterruptMessages(GameRules rules) {
        return rules.get(SHOW_AI_INTERRUPT_MESSAGES);
    }

    static int minimumAttackDamage(GameRules rules) {
        return rules.get(MINIMUM_ATTACK_DAMAGE);
    }

    static boolean projectileSteeringOnly(GameRules rules) {
        return rules.get(PROJECTILE_STEERING_ONLY);
    }

    static int projectileAiSeconds(GameRules rules) {
        return rules.get(PROJECTILE_AI_SECONDS);
    }

    static int droppedItemAiSeconds(GameRules rules) {
        return rules.get(DROPPED_ITEM_AI_SECONDS);
    }

    static boolean skipSpawnedObjectAI(GameRules rules) {
        return rules.get(SKIP_SPAWNED_OBJECT_AI);
    }

    static RandomMode randomMode(GameRules rules) {
        return RandomMode.values()[rules.get(RANDOM_MODE)];
    }

    static int randomAggroChance(GameRules rules) {
        return rules.get(RANDOM_AGGRO_CHANCE);
    }

    static int activeRerollDays(GameRules rules) {
        int days = rules.get(REROLL_DAYS);
        return days == 0 || randomMode(rules) == RandomMode.OFF ? 0 : days;
    }

    private static void onRuleChanged(net.minecraft.server.MinecraftServer server, GameRule<?> rule, Object newValue) {
        if (rule == SHOW_AI_NAMES) {
            boolean enabled = Boolean.TRUE.equals(newValue);
            for (var level : server.getAllLevels()) {
                for (var entity : level.getAllEntities()) DriverNameTag.sync(entity, enabled);
            }
        }
        if (rule == animationRedirect() && Boolean.FALSE.equals(newValue)) {
            for (var level : server.getAllLevels()) {
                for (var entity : level.getAllEntities()) {
                    DriverBoneState.clear(entity);
                }
            }
        }
        if (rule == RANDOM_MODE || rule == INCLUDE_NO_AI || rule == SPLIT_ITEMS || rule == PER_ENTITY) {
            RandomAI.rulesChanged(server);
        }
        if (rule == RANDOM_MODE || rule == REROLL_DAYS) {
            RandomAI.rerollScheduleChanged(server);
        }
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("rule")
            .executes(ctx -> showRules(ctx.getSource()))
            .then(booleanCommand("animationRedirect", ANIMATION_REDIRECT))
            .then(booleanCommand("muteAiAmbientSounds", MUTE_AI_AMBIENT_SOUNDS))
            .then(booleanCommand("showAiNames", SHOW_AI_NAMES))
            .then(booleanCommand("showAiInterruptMessages", SHOW_AI_INTERRUPT_MESSAGES))
            .then(integerCommand("minimumAttackDamage", "damage", MINIMUM_ATTACK_DAMAGE))
            .then(booleanCommand("projectileSteeringOnly", PROJECTILE_STEERING_ONLY))
            .then(integerCommand("projectileAiSeconds", "seconds", PROJECTILE_AI_SECONDS))
            .then(integerCommand("droppedItemAiSeconds", "seconds", DROPPED_ITEM_AI_SECONDS))
            .then(booleanCommand("skipSpawnedObjectAI", SKIP_SPAWNED_OBJECT_AI))
            .then(modeCommand())
            .then(Commands.literal("reroll").executes(ctx -> reroll(ctx.getSource())))
            .then(integerCommand("rerollDays", "days", REROLL_DAYS))
            .then(booleanCommand("includeNoAI", INCLUDE_NO_AI))
            .then(booleanCommand("splitItems", SPLIT_ITEMS))
            .then(booleanCommand("perEntity", PER_ENTITY))
            .then(integerCommand("randomAggroChance", "percent", RANDOM_AGGRO_CHANCE))
            .then(RandomAIRestrictions.blacklistCommand(RandomAIRestrictions.Blacklist.ENTITY))
            .then(RandomAIRestrictions.blacklistCommand(RandomAIRestrictions.Blacklist.AI))
            .then(RandomAIRestrictions.overrideCommand())
            .then(OverlayRules.command());
    }

    private static GameRule<Boolean> booleanRule(String id, boolean defaultValue) {
        return GameRuleBuilder.forBoolean(defaultValue).category(GameRuleCategory.MOBS)
            .buildAndRegister(Identifier.fromNamespaceAndPath(AISwap.MODID, id));
    }

    private static GameRule<Integer> integerRule(String id, int max, int defaultValue) {
        return GameRuleBuilder.forInteger(defaultValue).range(0, max).category(GameRuleCategory.MOBS)
            .buildAndRegister(Identifier.fromNamespaceAndPath(AISwap.MODID, id));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> booleanCommand(String name, GameRule<Boolean> rule) {
        return Commands.literal(name)
            .executes(ctx -> showBoolean(ctx.getSource(), name, rule, false))
            .then(Commands.argument("enabled", BoolArgumentType.bool()).executes(ctx -> {
                var source = ctx.getSource();
                var server = source.getServer();
                server.getGameRules().set(rule, BoolArgumentType.getBool(ctx, "enabled"), server);
                return showBoolean(source, name, rule, true);
            }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> integerCommand(String name, String argument, GameRule<Integer> rule) {
        return Commands.literal(name)
            .executes(ctx -> showInteger(ctx.getSource(), name, rule, false))
            .then(Commands.argument(argument, rule.argument()).executes(ctx -> {
                var source = ctx.getSource();
                var server = source.getServer();
                int value = IntegerArgumentType.getInteger(ctx, argument);
                server.getGameRules().set(rule, value, server);
                return showInteger(source, name, rule, true);
            }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> modeCommand() {
        var command = Commands.literal("randomMode").executes(ctx -> showMode(ctx.getSource(), false));
        for (var mode : RandomMode.values()) {
            command.then(Commands.literal(mode.commandName()).executes(ctx -> {
                var source = ctx.getSource();
                var server = source.getServer();
                server.getGameRules().set(RANDOM_MODE, mode.ordinal(), server);
                showMode(source, true);
                return 1;
            }));
        }
        return command;
    }

    private static int reroll(CommandSourceStack source) {
        var server = source.getServer();
        var rules = server.getGameRules();
        var mode = randomMode(rules);
        if (mode == RandomMode.OFF) {
            mode = RandomMode.SHUFFLE;
            rules.set(RANDOM_MODE, mode.ordinal(), server);
        }
        RandomAI.reroll(server);
        String modeName = mode.commandName();
        source.sendSuccess(() -> Component.translatable("commands.aiswap.reroll.success", modeName), true);
        return 1;
    }

    private static int showRules(CommandSourceStack source) {
        showMode(source, false);
        showInteger(source, "rerollDays", REROLL_DAYS, false);
        showBoolean(source, "includeNoAI", INCLUDE_NO_AI, false);
        showBoolean(source, "splitItems", SPLIT_ITEMS, false);
        showBoolean(source, "perEntity", PER_ENTITY, false);
        showInteger(source, "randomAggroChance", RANDOM_AGGRO_CHANCE, false);
        showBoolean(source, "muteAiAmbientSounds", MUTE_AI_AMBIENT_SOUNDS, false);
        showBoolean(source, "showAiNames", SHOW_AI_NAMES, false);
        showBoolean(source, "showAiInterruptMessages", SHOW_AI_INTERRUPT_MESSAGES, false);
        showInteger(source, "minimumAttackDamage", MINIMUM_ATTACK_DAMAGE, false);
        showBoolean(source, "projectileSteeringOnly", PROJECTILE_STEERING_ONLY, false);
        showInteger(source, "projectileAiSeconds", PROJECTILE_AI_SECONDS, false);
        showInteger(source, "droppedItemAiSeconds", DROPPED_ITEM_AI_SECONDS, false);
        showBoolean(source, "skipSpawnedObjectAI", SKIP_SPAWNED_OBJECT_AI, false);
        return showBoolean(source, "animationRedirect", animationRedirect(), false);
    }

    private static int showBoolean(CommandSourceStack source, String name, GameRule<Boolean> rule, boolean changed) {
        boolean enabled = source.getServer().getGameRules().get(rule);
        source.sendSuccess(() -> Component.literal(name + " = " + enabled), changed);
        return enabled ? 1 : 0;
    }

    private static int showMode(CommandSourceStack source, boolean changed) {
        var mode = randomMode(source.getServer().getGameRules());
        source.sendSuccess(() -> Component.literal("randomMode = " + mode.commandName()), changed);
        return mode.ordinal();
    }

    private static int showInteger(CommandSourceStack source, String name, GameRule<Integer> rule, boolean changed) {
        int value = source.getServer().getGameRules().get(rule);
        source.sendSuccess(() -> Component.literal(name + " = " + value), changed);
        return value;
    }
}
