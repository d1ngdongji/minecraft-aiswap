package com.otto.djgun;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.otto.djgun.common.RandomAssignments.RandomMode;
import com.otto.djgun.common.RandomAssignments.RandomSettings;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.GameRuleChangedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AISwapRules {
    private static final DeferredRegister<GameRule<?>> RULES = DeferredRegister.create(Registries.GAME_RULE, AISwap.MODID);
    private static final Supplier<GameRule<Boolean>> ANIMATION_REDIRECT = registerBoolean("animation_redirect", true);
    private static final Supplier<GameRule<Boolean>> MUTE_AI_AMBIENT_SOUNDS = registerBoolean("mute_ai_ambient_sounds", true);
    private static final Supplier<GameRule<Boolean>> SHOW_AI_NAMES = registerBoolean("show_ai_names");
    private static final Supplier<GameRule<Boolean>> SHOW_AI_INTERRUPT_MESSAGES = registerBoolean("show_ai_interrupt_messages");
    private static final Supplier<GameRule<Integer>> MINIMUM_ATTACK_DAMAGE = registerInteger("minimum_attack_damage", 2048, 1);
    private static final Supplier<GameRule<Boolean>> PROJECTILE_STEERING_ONLY = registerBoolean("projectile_steering_only", true);
    private static final Supplier<GameRule<Integer>> PROJECTILE_AI_SECONDS = registerInteger("projectile_ai_seconds", Integer.MAX_VALUE, 10);
    private static final Supplier<GameRule<Integer>> DROPPED_ITEM_AI_SECONDS = registerInteger("dropped_item_ai_seconds", Integer.MAX_VALUE, 10);
    private static final Supplier<GameRule<Boolean>> SKIP_SPAWNED_OBJECT_AI = registerBoolean("skip_spawned_object_ai", true);
    private static final Supplier<GameRule<Integer>> RANDOM_MODE = registerInteger("random_mode", 2);
    private static final Supplier<GameRule<Integer>> REROLL_DAYS = registerInteger("reroll_days", Integer.MAX_VALUE);
    private static final Supplier<GameRule<Boolean>> INCLUDE_NO_AI = registerBoolean("include_no_ai");
    private static final Supplier<GameRule<Boolean>> SPLIT_ITEMS = registerBoolean("split_items");
    private static final Supplier<GameRule<Boolean>> PER_ENTITY = registerBoolean("per_entity");
    private static final Supplier<GameRule<Integer>> RANDOM_AGGRO_CHANCE = registerInteger("random_aggro_chance", 100);

    private AISwapRules() {}

    static void register(IEventBus bus) {
        RULES.register(bus);
    }

    static GameRule<Boolean> animationRedirect() {
        return ANIMATION_REDIRECT.get();
    }

    static boolean muteAiAmbientSounds(GameRules rules) {
        return rules.get(MUTE_AI_AMBIENT_SOUNDS.get());
    }

    static boolean showAiNames(GameRules rules) {
        return rules.get(SHOW_AI_NAMES.get());
    }

    public static boolean showAiInterruptMessages(GameRules rules) {
        return rules.get(SHOW_AI_INTERRUPT_MESSAGES.get());
    }

    static int minimumAttackDamage(GameRules rules) {
        return rules.get(MINIMUM_ATTACK_DAMAGE.get());
    }

    static boolean projectileSteeringOnly(GameRules rules) {
        return rules.get(PROJECTILE_STEERING_ONLY.get());
    }

    static int projectileAiSeconds(GameRules rules) {
        return rules.get(PROJECTILE_AI_SECONDS.get());
    }

    static int droppedItemAiSeconds(GameRules rules) {
        return rules.get(DROPPED_ITEM_AI_SECONDS.get());
    }

    static boolean skipSpawnedObjectAI(GameRules rules) {
        return rules.get(SKIP_SPAWNED_OBJECT_AI.get());
    }

    static RandomMode randomMode(GameRules rules) {
        return RandomMode.values()[rules.get(RANDOM_MODE.get())];
    }

    static RandomSettings randomSettings(GameRules rules) {
        return new RandomSettings(randomMode(rules), rules.get(INCLUDE_NO_AI.get()),
            rules.get(SPLIT_ITEMS.get()), rules.get(PER_ENTITY.get()));
    }

    static int randomAggroChance(GameRules rules) {
        return rules.get(RANDOM_AGGRO_CHANCE.get());
    }

    static int activeRerollDays(GameRules rules) {
        int days = rules.get(REROLL_DAYS.get());
        return days == 0 || randomMode(rules) == RandomMode.OFF ? 0 : days;
    }

    static void onRuleChanged(GameRuleChangedEvent event) {
        var rule = event.getGameRule();
        if (rule == SHOW_AI_NAMES.get()) {
            boolean enabled = Boolean.TRUE.equals(event.getNewValue());
            for (var level : event.getServer().getAllLevels()) {
                for (var entity : level.getAllEntities()) {
                    DriverNameTag.sync(entity, enabled);
                }
            }
        }
        if (rule == animationRedirect() && Boolean.FALSE.equals(event.getNewValue())) {
            for (var level : event.getServer().getAllLevels()) {
                for (var entity : level.getAllEntities()) {
                    DriverBoneState.clear(entity);
                }
            }
        }
        if (rule == RANDOM_MODE.get() || rule == INCLUDE_NO_AI.get() || rule == SPLIT_ITEMS.get() || rule == PER_ENTITY.get()) {
            RandomAI.rulesChanged(event.getServer());
        }
        if (rule == RANDOM_MODE.get() || rule == REROLL_DAYS.get()) {
            RandomAI.rerollScheduleChanged(event.getServer());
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

    private static Supplier<GameRule<Boolean>> registerBoolean(String id) {
        return registerBoolean(id, false);
    }

    private static Supplier<GameRule<Boolean>> registerBoolean(String id, boolean defaultValue) {
        return RULES.register(id, () -> new GameRule<>(GameRuleCategory.MOBS, GameRuleType.BOOL, BoolArgumentType.bool(),
            GameRuleTypeVisitor::visitBoolean, Codec.BOOL, value -> value ? 1 : 0, defaultValue, FeatureFlagSet.of()));
    }

    private static Supplier<GameRule<Integer>> registerInteger(String id, int max) {
        return registerInteger(id, max, 0);
    }

    private static Supplier<GameRule<Integer>> registerInteger(String id, int max, int defaultValue) {
        return RULES.register(id, () -> new GameRule<>(GameRuleCategory.MOBS, GameRuleType.INT, IntegerArgumentType.integer(0, max),
            GameRuleTypeVisitor::visitInteger, Codec.intRange(0, max), value -> value, defaultValue, FeatureFlagSet.of()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> booleanCommand(String name, Supplier<GameRule<Boolean>> rule) {
        return Commands.literal(name)
            .executes(ctx -> showBoolean(ctx.getSource(), name, rule.get(), false))
            .then(Commands.argument("enabled", BoolArgumentType.bool()).executes(ctx -> {
                var source = ctx.getSource();
                var server = source.getServer();
                server.getGameRules().set(rule.get(), BoolArgumentType.getBool(ctx, "enabled"), server);
                return showBoolean(source, name, rule.get(), true);
            }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> integerCommand(String name, String argument, Supplier<GameRule<Integer>> rule) {
        return Commands.literal(name)
            .executes(ctx -> showInteger(ctx.getSource(), name, rule.get(), false))
            .then(Commands.argument(argument, rule.get().argument()).executes(ctx -> {
                var source = ctx.getSource();
                var server = source.getServer();
                server.getGameRules().set(rule.get(), IntegerArgumentType.getInteger(ctx, argument), server);
                return showInteger(source, name, rule.get(), true);
            }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> modeCommand() {
        var command = Commands.literal("randomMode").executes(ctx -> showMode(ctx.getSource(), false));
        for (var mode : RandomMode.values()) {
            command.then(Commands.literal(mode.commandName()).executes(ctx -> {
                var source = ctx.getSource();
                var server = source.getServer();
                server.getGameRules().set(RANDOM_MODE.get(), mode.ordinal(), server);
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
            rules.set(RANDOM_MODE.get(), mode.ordinal(), server);
        }
        RandomAI.reroll(server);
        String modeName = mode.commandName();
        source.sendSuccess(() -> Component.translatable("commands.aiswap.reroll.success", modeName), true);
        return 1;
    }

    private static int showRules(CommandSourceStack source) {
        showMode(source, false);
        showInteger(source, "rerollDays", REROLL_DAYS.get(), false);
        showBoolean(source, "includeNoAI", INCLUDE_NO_AI.get(), false);
        showBoolean(source, "splitItems", SPLIT_ITEMS.get(), false);
        showBoolean(source, "perEntity", PER_ENTITY.get(), false);
        showInteger(source, "randomAggroChance", RANDOM_AGGRO_CHANCE.get(), false);
        showBoolean(source, "muteAiAmbientSounds", MUTE_AI_AMBIENT_SOUNDS.get(), false);
        showBoolean(source, "showAiNames", SHOW_AI_NAMES.get(), false);
        showBoolean(source, "showAiInterruptMessages", SHOW_AI_INTERRUPT_MESSAGES.get(), false);
        showInteger(source, "minimumAttackDamage", MINIMUM_ATTACK_DAMAGE.get(), false);
        showBoolean(source, "projectileSteeringOnly", PROJECTILE_STEERING_ONLY.get(), false);
        showInteger(source, "projectileAiSeconds", PROJECTILE_AI_SECONDS.get(), false);
        showInteger(source, "droppedItemAiSeconds", DROPPED_ITEM_AI_SECONDS.get(), false);
        showBoolean(source, "skipSpawnedObjectAI", SKIP_SPAWNED_OBJECT_AI.get(), false);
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
