package com.otto.djgun;

import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import com.otto.djgun.mixin.OverlayMobTargetMixin;

public final class OverlayTargets {
    static final String NONE = "none";
    static final String NATIVE = "native";
    private static final Identifier HOMING = Identifier.parse("minecraft:shulker_bullet");
    private static final ThreadLocal<Mob> FOLLOWER = new ThreadLocal<>();

    private OverlayTargets() {}

    @FunctionalInterface
    interface Selection {
        int apply(CommandContext<CommandSourceStack> context, String choice) throws CommandSyntaxException;
    }

    static void options(ArgumentBuilder<CommandSourceStack, ?> parent, Selection select) {
        parent.then(Commands.literal(NONE).executes(ctx -> select.apply(ctx, NONE)))
            .then(Commands.literal(NATIVE).executes(ctx -> select.apply(ctx, NATIVE)))
            .then(Commands.argument("authority", IdentifierArgument.id()).suggests((ctx, builder) ->
                SharedSuggestionProvider.suggestResource(MobCatalog.types(ctx.getSource().getLevel()).stream()
                    .map(EntityType::getKey).filter(OverlayTargets::canLead), builder))
                .executes(ctx -> select.apply(ctx, IdentifierArgument.getId(ctx, "authority").toString())));
    }

    static boolean canLead(Identifier id) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        return type != null && (!Guidance.TYPES.contains(type) || HOMING.equals(id));
    }

    static boolean configured(Entity host) {
        return !NONE.equals(authority(host));
    }

    static String authority(Entity host) {
        if (!EntityHosts.hasOverlays(host)) return NONE;
        var choice = EntityHosts.targetAuthority(host);
        if (NATIVE.equals(choice)) return EntityHosts.keepsNativeAi(host) ? NATIVE : NONE;
        return EntityHosts.overlays(host).stream().anyMatch(source -> source.id().toString().equals(choice)) ? choice : NONE;
    }

    static LivingEntity attackTarget(Entity host, Mob source) {
        var target = source.getTarget();
        if (target == null) {
            var memory = source.getBrain().getMemoryInternal(MemoryModuleType.ATTACK_TARGET);
            if (memory != null) target = memory.orElse(null);
        }
        return valid(host, target);
    }

    static LivingEntity valid(Entity host, LivingEntity target) {
        if (target == null || target == host || target.level() != host.level() || !target.isAlive()) return null;
        return target instanceof Player player && (player.isCreative() || player.isSpectator()) ? null : target;
    }

    static void synchronize(Mob follower, LivingEntity target) {
        var allowed = target != null && follower.canAttack(target) ? target : null;
        ((OverlayMobTargetMixin) follower).aiswap$setSharedTarget(allowed);
        var brain = follower.getBrain();
        if (brain.getMemoryInternal(MemoryModuleType.ATTACK_TARGET) != null) {
            brain.setMemory(MemoryModuleType.ATTACK_TARGET, allowed);
        }
    }

    static void follow(Mob mob, LivingEntity target, Runnable tick) {
        synchronize(mob, target);
        Mob previous = FOLLOWER.get();
        FOLLOWER.set(mob);
        try {
            tick.run();
        } finally {
            if (previous == null) FOLLOWER.remove();
            else FOLLOWER.set(previous);
        }
    }

    public static boolean follows(Mob mob) {
        return FOLLOWER.get() == mob;
    }

    public static boolean locks(Brain<?> brain, MemoryModuleType<?> type) {
        var follower = FOLLOWER.get();
        return type == MemoryModuleType.ATTACK_TARGET && follower != null && follower.getBrain() == brain;
    }
}
