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
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.entity.projectile.Projectile;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

public final class EntityHosts {
    static final AttachmentType<String> SOURCE = AttachmentTypes.persistent("object_ai", Codec.STRING);
    static final AttachmentType<Long> AI_STARTED = AttachmentTypes.persistent("object_ai_started", Codec.LONG);
    static final AttachmentType<State> STATE = AttachmentTypes.transientData("driver", State::new);
    static final class State {
        BehaviorDriver driver;
        int projectileImpactTick = -1;
    }

    static boolean selectable(Entity e) {
        return e != null && e.isAlive() && !(e instanceof Player) && !(e instanceof EnderDragonPart);
    }

    static EntityType<?> current(Entity e) {
        if (e instanceof TestSubject subject) return subject.aiswap$current();
        if (!e.hasAttached(SOURCE)) return null;
        var id = Identifier.tryParse(e.getAttached(SOURCE));
        return id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }

    static void apply(Entity e, EntityType<?> type) {
        if (e instanceof TestSubject subject) {
            subject.aiswap$apply(type);
            syncName(e);
            return;
        }
        if (current(e) != type) HostInteractionState.release(e);
        release(e);
        if (type == null) {
            e.removeAttached(SOURCE);
            e.removeAttached(AI_STARTED);
            HostMovement.restorePrediction(e);
        } else {
            e.setAttached(SOURCE, EntityType.getKey(type).toString());
            if (isThrowableOrDrop(e) && !e.hasAttached(AI_STARTED)) e.setAttached(AI_STARTED, e.level().getGameTime());
        }
        syncName(e);
    }

    private static void syncName(Entity entity) {
        if (entity.level() instanceof ServerLevel level) {
            DriverNameTag.sync(entity, AISwapRules.showAiNames(level.getGameRules()));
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
        if (!entity.hasAttached(SOURCE) || !isThrowableOrDrop(entity) || !(entity.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        // Existing saves may have a source without a start tick.
        if (!entity.hasAttached(AI_STARTED)) entity.setAttached(AI_STARTED, now);
        int seconds = timeoutSeconds(entity, level);
        if (seconds == 0 || now - entity.getAttached(AI_STARTED) < (long) seconds * SharedConstants.TICKS_PER_SECOND) return false;

        RandomAI.suppressAutomatic(entity);
        apply(entity, null);
        return true;
    }

    static void preventSpawnLoop(Entity host, Entity spawned) {
        if (isThrowableOrDrop(spawned) && isThrowableOrDrop(host) && host.hasAttached(SOURCE)
            && host.level() instanceof ServerLevel level && AISwapRules.skipSpawnedObjectAI(level.getGameRules())) {
            // The spawned object could otherwise borrow AI and repeat the effect.
            RandomAI.suppressAutomatic(spawned);
        }
    }

    static void release(Entity e) {
        if (!e.hasAttached(STATE)) return;
        var driver = e.getAttached(STATE).driver;
        e.removeAttached(STATE);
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
        var state = host.getAttachedOrCreate(STATE);
        if (state.driver == null) state.driver = BehaviorDriver.create(host, type, level);
        return state.driver;
    }

    public static void projectileImpact(Projectile projectile) {
        if (projectile.level() instanceof ServerLevel && projectile.hasAttached(SOURCE)) {
            projectile.getAttachedOrCreate(STATE).projectileImpactTick = projectile.tickCount;
        }
    }

    public static void tick(Entity e) {
        if (!(e.level() instanceof ServerLevel level)) return;
        if (!(e instanceof Mob) && selectable(e) && e.hasAttached(SOURCE)) tickObject(e, level);
        if (AISwapRules.showAiNames(level.getGameRules())) DriverNameTag.sync(e, true);
    }

    private static void tickObject(Entity e, ServerLevel level) {
        try {
            if (expireAI(e)) return;
            // Preserve the velocity set by vanilla when an impact leaves the projectile alive.
            if (!(e instanceof Projectile) || e.getAttachedOrCreate(STATE).projectileImpactTick != e.tickCount) {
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
