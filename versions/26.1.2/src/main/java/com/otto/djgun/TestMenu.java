package com.otto.djgun;

import java.util.List;
import java.util.UUID;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class TestMenu {
    static final int RANGE = 24;

    private TestMenu() {}

    static void registerCommands(RegisterCommandsEvent event) {
        var changes = Commands.argument("mob", UuidArgument.uuid());
        changes.then(Commands.argument("source", IdentifierArgument.id())
            .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                MobCatalog.types(ctx.getSource().getLevel()).stream().map(EntityType::getKey), builder))
            .executes(ctx -> {
                var type = BuiltInRegistries.ENTITY_TYPE.getOptional(IdentifierArgument.getId(ctx, "source")).orElse(null);
                if (type == null || !MobCatalog.types(ctx.getSource().getLevel()).contains(type)) {
                    ctx.getSource().sendFailure(Component.literal("找不到这个实体 AI。"));
                    return 0;
                }
                return change(ctx, type);
            }));
        changes.then(Commands.literal("restore").executes(ctx -> change(ctx, null)));
        event.getDispatcher().register(Commands.literal("aiswap").requires(TestMenu::canTest)
            .executes(ctx -> ctx.getSource().getEntity() instanceof ServerPlayer player
                ? open(player) : ConsoleAccess.showHelp(ctx.getSource()))
            .then(Commands.literal("nearby")
                .requires(source -> source.getEntity() instanceof ServerPlayer)
                .executes(ctx -> nearby(ctx.getSource().getPlayerOrException(), 1))
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                    .executes(ctx -> nearby(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "page")))))
            .then(Commands.literal("select")
                .requires(source -> source.getEntity() instanceof ServerPlayer)
                .then(Commands.argument("mob", UuidArgument.uuid())
                    .executes(ctx -> selectPage(ctx, 1))
                    .then(Commands.argument("page", IntegerArgumentType.integer(1))
                        .executes(ctx -> selectPage(ctx, IntegerArgumentType.getInteger(ctx, "page"))))))
            .then(Commands.literal("apply").then(changes))
            .then(SelectorMenu.command())
            .then(RuleMenu.command())
            .then(OverlayMenu.command())
            .then(AISwapRules.command())
            .then(SelfTestCommand.command()));
    }

    static boolean canTest(CommandSourceStack source) {
        return Commands.LEVEL_GAMEMASTERS.check(source.permissions())
            || (source.getEntity() instanceof ServerPlayer player
                && source.getServer().isSingleplayerOwner(player.nameAndId()));
    }

    private static int open(ServerPlayer player) {
        return open(player, false);
    }

    static int open(ServerPlayer player, boolean overlay) {
        Vec3 start = player.getEyePosition();
        // Stop the ray at the first solid block, even when another mob is behind it.
        Vec3 end = player.pick(RANGE, 1.0F, false).getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player, start, end,
            player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1),
            e -> e.isPickable() && !e.isSpectator(), start.distanceToSqr(end));
        if (hit != null && EntityHosts.selectable(hit.getEntity())) {
            return overlay ? OverlayMenu.show(player, hit.getEntity(), 1) : profiles(player, hit.getEntity(), 1);
        }
        return nearby(player, 1, overlay);
    }

    private static int nearby(ServerPlayer player, int requestedPage) {
        return nearby(player, requestedPage, false);
    }

    static int nearby(ServerPlayer player, int requestedPage, boolean overlay) {
        return SelectorMenu.nearby(player, requestedPage, overlay);
    }

    private static int selectPage(CommandContext<CommandSourceStack> ctx, int page) throws CommandSyntaxException {
        Entity mob = resolve(ctx);
        return mob == null ? 0 : profiles(ctx.getSource().getPlayerOrException(), mob, page);
    }

    static int profiles(ServerPlayer player, Entity mob, int requestedPage) {
        return SelectorMenu.sources(player, mob, requestedPage, false);
    }

    static Entity resolve(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        UUID id = UuidArgument.getUuid(ctx, "mob");
        // Console / RCON has no body to measure range or line of sight from, so it addresses the entity
        // by uuid alone. A player still has to be looking at a nearby, visible target.
        if (!(ctx.getSource().getEntity() instanceof ServerPlayer player)) {
            Entity entity = ctx.getSource().getLevel().getEntity(id);
            if (EntityHosts.selectable(entity)) return entity;
            ctx.getSource().sendFailure(Component.literal("No loaded entity with that uuid."));
            return null;
        }
        Entity mob = player.level().getEntity(id);
        if (EntityHosts.selectable(mob)
            && player.distanceToSqr(mob) <= RANGE * RANGE && player.hasLineOfSight(mob)) return mob;
        ctx.getSource().sendFailure(Component.literal("目标已离开视野或不在 24 格内。用 /aiswap 重新选择。"));
        return null;
    }

    private static int change(CommandContext<CommandSourceStack> ctx, EntityType<?> profile) throws CommandSyntaxException {
        Entity mob = resolve(ctx);
        if (mob == null) return 0;
        if (mob instanceof Mob living && living.isNoAi() && profile != null) {
            ctx.getSource().sendFailure(Component.literal("此实体当前无法应用测试 AI。"));
            return 0;
        }
        // Picking the body's own species should run its complete vanilla AI.
        EntityType<?> borrowed = mob.getType() == profile ? null : profile;
        if (borrowed == EntityType.TRIDENT && ctx.getSource().getEntity() instanceof ServerPlayer player
            && Guidance.canReturnTo(mob, player)) {
            mob.getPersistentData().store(Guidance.RETURN_TO, UUIDUtil.CODEC, player.getUUID());
        } else {
            if (borrowed == EntityType.TRIDENT && Guidance.tridentOwner(mob) == null) {
                ctx.getSource().sendFailure(Component.literal(
                    "Trident AI needs a live return target in this dimension. Run the command as a nearby player."));
                return 0;
            }
            mob.getPersistentData().remove(Guidance.RETURN_TO);
        }
        EntityHosts.setOverlayRuleAssignment(mob, OverlayRules.MANUAL);
        EntityHosts.setTargetAuthority(mob, null);
        EntityHosts.setOverlays(mob, List.of());
        EntityHosts.apply(mob, borrowed);
        RandomAI.manualOverride(mob, ctx.getSource().getServer());
        ConsoleAccess.send(ctx.getSource(), SelectorMenu.details(mob).append("  当前 AI · ").append(SelectorMenu.current(mob)));
        return 1;
    }

}
