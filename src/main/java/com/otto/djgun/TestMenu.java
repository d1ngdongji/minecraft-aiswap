package com.otto.djgun;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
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
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class TestMenu {
    private static final int RANGE = 24;
    private static final int PAGE_SIZE = 8;
    private static final String NEARBY = "/aiswap nearby";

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
            .executes(ctx -> open(ctx.getSource().getPlayerOrException()))
            .then(Commands.literal("nearby")
                .executes(ctx -> nearby(ctx.getSource().getPlayerOrException(), 1))
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                    .executes(ctx -> nearby(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "page")))))
            .then(Commands.literal("select").then(Commands.argument("mob", UuidArgument.uuid())
                .executes(ctx -> selectPage(ctx, 1))
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                    .executes(ctx -> selectPage(ctx, IntegerArgumentType.getInteger(ctx, "page"))))))
            .then(Commands.literal("apply").then(changes))
            .then(AISwapRules.command())
            .then(SelfTestCommand.command()));
    }

    static boolean canTest(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            return source.getServer().isSingleplayerOwner(player.nameAndId())
                || Commands.LEVEL_GAMEMASTERS.check(source.permissions());
        }
        // The 26.3 original only allowed an in-game player. A dedicated server also needs the
        // administrative entry points (console / RCON) to run /aiswap apply; the interactive menu
        // still requires a player, because it sends clickable chat text.
        return Commands.LEVEL_GAMEMASTERS.check(source.permissions());
    }

    private static int open(ServerPlayer player) {
        Vec3 start = player.getEyePosition();
        // Stop the ray at the first solid block, even when another mob is behind it.
        Vec3 end = player.pick(RANGE, 1.0F, false).getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player, start, end,
            player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1),
            e -> e.isPickable() && !e.isSpectator(), start.distanceToSqr(end));
        if (hit != null && EntityHosts.selectable(hit.getEntity())) return profiles(player, hit.getEntity(), 1);
        return nearby(player, 1);
    }

    private static int nearby(ServerPlayer player, int requestedPage) {
        List<Entity> mobs = player.level().getEntitiesOfClass(Entity.class, player.getBoundingBox().inflate(RANGE),
            mob -> EntityHosts.selectable(mob) && player.distanceToSqr(mob) <= RANGE * RANGE && player.hasLineOfSight(mob));
        mobs.sort(Comparator.<Entity>comparingDouble(player::distanceToSqr).thenComparingInt(Entity::getId));
        int pages = Math.max(1, (mobs.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.min(requestedPage, pages);
        var buttons = new ArrayList<ActionButton>();
        int first = (page - 1) * PAGE_SIZE;
        for (Entity mob : mobs.subList(first, Math.min(mobs.size(), first + PAGE_SIZE))) {
            Component label = mob.getName().copy().append(" · " + Math.round(player.distanceTo(mob)) + " 格 · #" + mob.getId());
            buttons.add(button(label, details(mob).append("  当前 AI · ").append(current(mob)),
                "/aiswap select " + mob.getUUID()));
        }
        if (page > 1) buttons.add(button("上一页", NEARBY + " " + (page - 1)));
        if (page < pages) buttons.add(button("下一页", NEARBY + " " + (page + 1)));
        buttons.add(button("刷新列表", NEARBY + " " + page));
        Component body = Component.literal(mobs.isEmpty() ? "24 格内没有可见实体。靠近实体后刷新。"
            : "选择 24 格内的实体 · 第 " + page + " / " + pages + " 页");
        return show(player, "选择测试实体", body, buttons);
    }

    private static int selectPage(CommandContext<CommandSourceStack> ctx, int page) throws CommandSyntaxException {
        Entity mob = resolve(ctx);
        return mob == null ? 0 : profiles(ctx.getSource().getPlayerOrException(), mob, page);
    }

    static int profiles(ServerPlayer player, Entity mob, int requestedPage) {
        var body = details(mob).append("\n当前 AI · ").append(current(mob));
        var buttons = new ArrayList<ActionButton>();
        if (!(mob instanceof Mob living && living.isNoAi())) {
            var sources = MobCatalog.types(player.level());
            int pages = Math.max(1, (sources.size() + PAGE_SIZE - 1) / PAGE_SIZE);
            int page = Math.min(requestedPage, pages);
            body.append(" · " + sources.size() + " 种 · 第 " + page + " / " + pages + " 页");
            int first = (page - 1) * PAGE_SIZE;
            for (var source : sources.subList(first, Math.min(first + PAGE_SIZE, sources.size()))) {
                String id = EntityType.getKey(source).toString();
                var hint = Component.literal(id);
                if (source == mob.getType()) hint.append(" · 原生 AI");
                buttons.add(button(source.getDescription().copy().append(" AI"), hint, "/aiswap apply " + mob.getUUID() + " " + id));
            }
            String select = "/aiswap select " + mob.getUUID() + " ";
            if (page > 1) buttons.add(button("上一页", select + (page - 1)));
            if (page < pages) buttons.add(button("下一页", select + (page + 1)));
        } else {
            body.append("\n此实体已设置 NoAI。");
        }
        if (EntityHosts.current(mob) != null) {
            buttons.add(button("恢复原生 AI", "/aiswap apply " + mob.getUUID() + " restore"));
        }
        buttons.add(button("选择其他实体", NEARBY));
        return show(player, "替换实体 AI", body, buttons);
    }

    private static Entity resolve(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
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
        EntityHosts.apply(mob, borrowed);
        RandomAI.manualOverride(mob, ctx.getSource().getServer());
        ConsoleAccess.send(ctx.getSource(), details(mob).append("  当前 AI · ").append(current(mob)));
        return 1;
    }

    private static Component current(Entity mob) {
        EntityType<?> profile = EntityHosts.current(mob);
        return profile == null ? Component.literal("原生") : profile.getDescription();
    }

    private static net.minecraft.network.chat.MutableComponent details(Entity mob) {
        return mob.getName().copy().append("  #" + mob.getId() + "  (" + mob.getBlockX() + ", "
            + mob.getBlockY() + ", " + mob.getBlockZ() + ")");
    }

    private static ActionButton button(String label, String command) {
        return button(Component.literal(label), Component.empty(), command);
    }

    private static ActionButton button(Component label, Component tooltip, String command) {
        return new ActionButton(new CommonButtonData(label, tooltip.equals(Component.empty()) ? Optional.empty() : Optional.of(tooltip), 145),
            Optional.of(new StaticAction(new ClickEvent.RunCommand(command))));
    }

    private static int show(ServerPlayer player, String title, Component body, List<ActionButton> buttons) {
        var common = new CommonDialogData(Component.literal(title), Optional.empty(), true, false, DialogAction.CLOSE,
            List.of(new PlainMessage(body, 300)), List.of());
        var close = new ActionButton(new CommonButtonData(Component.literal("关闭"), 145), Optional.empty());
        player.openDialog(Holder.direct(new MultiActionDialog(common, buttons, Optional.of(close), 2)));
        return 1;
    }
}
