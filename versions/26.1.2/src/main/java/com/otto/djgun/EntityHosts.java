package com.otto.djgun;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

final class EntityHosts {
    static final AttachmentType<String> SOURCE = AttachmentType.builder(() -> "").serialize(Codec.STRING.fieldOf("id")).build();
    static final AttachmentType<Long> AI_STARTED = AttachmentType.builder(() -> 0L).serialize(Codec.LONG.fieldOf("started_at")).build();
    static final AttachmentType<State> STATE = AttachmentType.builder(State::new).build();
    static final class State {
        BehaviorDriver driver;
        int projectileImpactTick = -1;
    }

    static boolean selectable(Entity e) {
        return e != null && e.isAlive() && !(e instanceof Player) && !(e instanceof PartEntity<?>);
    }

    static EntityType<?> current(Entity e) {
        if (e instanceof TestSubject subject) return subject.aiswap$current();
        if (!e.hasData(SOURCE)) return null;
        var id = Identifier.tryParse(e.getData(SOURCE));
        return id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }

    static void apply(Entity e, EntityType<?> type) {
        if (e instanceof TestSubject subject) { subject.aiswap$apply(type); return; }
        if (current(e) != type) HostInteractionState.release(e);
        release(e);
        if (type == null) {
            e.removeData(SOURCE);
            e.removeData(AI_STARTED);
            HostMovement.restorePrediction(e);
        } else {
            e.setData(SOURCE, EntityType.getKey(type).toString());
            if (isThrowableOrDrop(e) && !e.hasData(AI_STARTED)) e.setData(AI_STARTED, e.level().getGameTime());
        }
    }

    private static boolean isThrowable(Entity entity) {
        return entity instanceof Projectile || entity instanceof EyeOfEnder;
    }

    private static boolean isThrowableOrDrop(Entity entity) {
        return isThrowable(entity) || entity instanceof ItemEntity;
    }

    private static int timeoutSeconds(Entity entity, ServerLevel level) {
        if (isThrowable(entity)) return AISwapRules.projectileAiSeconds(level.getGameRules());
        return entity instanceof ItemEntity ? AISwapRules.droppedItemAiSeconds(level.getGameRules()) : 0;
    }

    static boolean expireAI(Entity entity) {
        if (!entity.hasData(SOURCE) || !isThrowableOrDrop(entity) || !(entity.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        // Existing saves may have a source without a start tick.
        if (!entity.hasData(AI_STARTED)) entity.setData(AI_STARTED, now);
        int seconds = timeoutSeconds(entity, level);
        if (seconds == 0 || now - entity.getData(AI_STARTED) < (long) seconds * SharedConstants.TICKS_PER_SECOND) return false;

        RandomAI.suppressAutomatic(entity);
        apply(entity, null);
        return true;
    }

    static void preventSpawnLoop(Entity host, Entity spawned) {
        if (isThrowableOrDrop(spawned) && isThrowableOrDrop(host) && host.hasData(SOURCE)
            && host.level() instanceof ServerLevel level && AISwapRules.skipSpawnedObjectAI(level.getGameRules())) {
            // The spawned object could otherwise borrow AI and repeat the effect.
            RandomAI.suppressAutomatic(spawned);
        }
    }

    static void release(Entity e) {
        if (!e.hasData(STATE)) return;
        var driver = e.getData(STATE).driver;
        e.removeData(STATE);
        if (driver != null) driver.close();
    }

    static BehaviorDriver driver(Entity host) {
        if (host instanceof TestSubject subject) return subject.aiswap$driver();
        if (!(host.level() instanceof ServerLevel level) || !selectable(host) || expireAI(host)) return null;
        return objectDriver(host, level);
    }

    private static BehaviorDriver objectDriver(Entity host, ServerLevel level) {
        EntityType<?> type = current(host);
        if (type == null) return null;
        var state = host.getData(STATE);
        if (state.driver == null) state.driver = BehaviorDriver.create(host, type, level);
        return state.driver;
    }

    static void projectileImpact(ProjectileImpactEvent event) {
        var projectile = event.getProjectile();
        if (projectile.level() instanceof ServerLevel && projectile.hasData(SOURCE)) {
            projectile.getData(STATE).projectileImpactTick = projectile.tickCount;
        }
    }

    static void tick(EntityTickEvent.Post event) {
        Entity e = event.getEntity();
        if (!(e.level() instanceof ServerLevel level)) return;
        if (!(e instanceof Mob) && selectable(e) && e.hasData(SOURCE)) tickObject(e, level);
        if (AISwapRules.showAiNames(level.getGameRules())) DriverNameTag.sync(e, true);
    }

    private static void tickObject(Entity e, ServerLevel level) {
        try {
            if (expireAI(e)) return;
            // Preserve the velocity set by vanilla when an impact leaves the projectile alive.
            if (!(e instanceof Projectile) || e.getData(STATE).projectileImpactTick != e.tickCount) {
                BehaviorDriver driver = objectDriver(e, level);
                if (driver == null) { apply(e, null); return; }
                driver.tick();
            }
            HostMovement.syncDriverMovement(e);
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Restoring entity {} after AI {} failed", e.getUUID(), current(e), ex);
            apply(e, null);
        }
    }
}
