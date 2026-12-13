package com.otto.djgun;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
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
    static final AttachmentType<List<OverlaySource>> OVERLAYS =
        AttachmentTypes.persistent("ai_overlays", OverlaySource.CODEC.listOf());
    static final AttachmentType<OverlayNative> OVERLAY_NATIVE =
        AttachmentTypes.persistent("overlay_native", OverlayNative.CODEC);
    static final AttachmentType<String> OVERLAY_RULE = AttachmentTypes.persistent("overlay_rule", Codec.STRING);
    static final AttachmentType<String> TARGET_AUTHORITY = AttachmentTypes.persistent("overlay_target_authority", Codec.STRING);
    static final class State {
        BehaviorDriver driver;
        OverlayDriver overlay;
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

    public static boolean hasOverlays(Entity host) {
        return host.hasAttached(OVERLAYS) && !host.getAttached(OVERLAYS).isEmpty();
    }

    static List<OverlaySource> overlays(Entity host) {
        return host.hasAttached(OVERLAYS) ? host.getAttached(OVERLAYS) : List.of();
    }

    static OverlayNative nativeOverlay(Entity host) {
        return host.hasAttached(OVERLAY_NATIVE) ? host.getAttached(OVERLAY_NATIVE) : OverlayRules.inheritedNative(host);
    }

    static void setNativeOverlay(Mob host, OverlayNative settings) {
        if (host.hasAttached(OVERLAY_NATIVE) && host.getAttached(OVERLAY_NATIVE).equals(settings)) return;
        host.setAttached(OVERLAY_NATIVE, settings);
        if (!settings.enabled() && host.hasAttached(STATE) && host.getAttached(STATE).overlay != null) {
            host.getAttached(STATE).overlay.forgetNativeRotation();
        }
    }

    public static boolean keepsNativeAi(Entity host) {
        return host instanceof Mob && hasOverlays(host) && nativeOverlay(host).enabled();
    }

    static void inheritNativeOverlay(Mob host) {
        if (host.hasAttached(OVERLAY_NATIVE)) host.removeAttached(OVERLAY_NATIVE);
    }

    public static boolean tickNativeOverlay(Mob host, Runnable nativeTick) {
        if (!keepsNativeAi(host)) return false;
        if (host instanceof EnderDragon dragon && (dragon.isDeadOrDying()
            || dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING)) return false;
        var overlay = overlayDriver(host);
        if (overlay == null) return false;
        overlay.tickWithNative(host, nativeOverlay(host), nativeTick);
        if (host.isAlive() && hasOverlays(host) && !(host.getControllingPassenger() instanceof Player)) {
            HostMovement.syncDriverMovement(host);
        } else {
            HostMovement.restorePrediction(host);
        }
        return true;
    }

    static SavedDataType<OverlayRules> overlayRuleData(Supplier<OverlayRules> factory, Codec<OverlayRules> codec) {
        return new SavedDataType<>(Identifier.fromNamespaceAndPath(AISwap.MODID, "overlay_rules"), factory, codec, null);
    }

    static String targetAuthority(Entity host) {
        return host.hasAttached(TARGET_AUTHORITY) ? host.getAttached(TARGET_AUTHORITY) : OverlayRules.inheritedAuthority(host);
    }

    static void setTargetAuthority(Entity host, String authority) {
        if (authority == null) {
            if (host.hasAttached(TARGET_AUTHORITY)) host.removeAttached(TARGET_AUTHORITY);
        } else {
            host.setAttached(TARGET_AUTHORITY, authority);
        }
    }

    static String overlayRuleAssignment(Entity host) {
        return host.hasAttached(OVERLAY_RULE) ? host.getAttached(OVERLAY_RULE) : null;
    }

    static void setOverlayRuleAssignment(Entity host, String assignment) {
        if (java.util.Objects.equals(overlayRuleAssignment(host), assignment)) return;
        if (assignment == null) host.removeAttached(OVERLAY_RULE);
        else host.setAttached(OVERLAY_RULE, assignment);
    }

    static void setOverlays(Entity host, List<OverlaySource> sources) {
        var previous = overlays(host);
        if (previous.equals(sources)) return;
        if (previous.isEmpty()) {
            if (current(host) != null) apply(host, null);
            else if (host instanceof TestSubject subject && !nativeOverlay(host).enabled()) subject.aiswap$resetBodyAi();
            if (isThrowableOrDrop(host)) host.setAttached(AI_STARTED, host.level().getGameTime());
        }

        if (sources.isEmpty()) {
            host.removeAttached(OVERLAYS);
            host.removeAttached(AI_STARTED);
            release(host);
            MobDriver.clearAnimation(host);
            HostMovement.restorePrediction(host);
            if (host instanceof Mob mob && !nativeOverlay(host).enabled()) mob.setAggressive(false);
        } else {
            host.setAttached(OVERLAYS, List.copyOf(sources));
            if (host.hasAttached(STATE) && host.getAttached(STATE).overlay != null) {
                host.getAttached(STATE).overlay.retain(sources);
            }
        }
        for (var entry : previous) {
            if (sources.stream().noneMatch(source -> source.id().equals(entry.id()))) {
                HostInteractionState.releaseOverlay(host, entry.id());
            }
        }
    }

    static OverlayDriver overlayDriver(Entity host) {
        if (!hasOverlays(host) || !(host.level() instanceof ServerLevel level)
            || !selectable(host) || host instanceof Mob mob && mob.isNoAi() || expireAI(host)) return null;
        var state = host.getAttachedOrCreate(STATE);
        if (state.overlay == null) state.overlay = new OverlayDriver(host, level);
        return state.overlay;
    }

    public static boolean tickMobOverlay(Mob host) {
        try {
            var overlay = overlayDriver(host);
            if (overlay == null) return false;
            overlay.tick(true);
            if (!host.isAlive()) return true;
            if (!hasOverlays(host)) return false;
            if (host.getControllingPassenger() instanceof Player) {
                HostMovement.restorePrediction(host);
                return false;
            }
            HostMovement.syncDriverMovement(host);
            return true;
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Restoring entity {} after overlay movement failed", host.getUUID(), ex);
            setOverlays(host, List.of());
            return false;
        }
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
        if (!(entity.hasAttached(SOURCE) || hasOverlays(entity)) || !isThrowableOrDrop(entity) || !(entity.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        // Existing saves may have a source without a start tick.
        if (!entity.hasAttached(AI_STARTED)) entity.setAttached(AI_STARTED, now);
        int seconds = timeoutSeconds(entity, level);
        if (seconds == 0 || now - entity.getAttached(AI_STARTED) < (long) seconds * SharedConstants.TICKS_PER_SECOND) return false;

        RandomAI.suppressAutomatic(entity);
        if (hasOverlays(entity)) {
            if (overlayRuleAssignment(entity) != null) setOverlayRuleAssignment(entity, OverlayRules.EXPIRED);
            setOverlays(entity, List.of());
        }
        else apply(entity, null);
        return true;
    }

    static void preventSpawnLoop(Entity host, Entity spawned) {
        if (isThrowableOrDrop(spawned) && isThrowableOrDrop(host) && (host.hasAttached(SOURCE) || hasOverlays(host))
            && host.level() instanceof ServerLevel level && AISwapRules.skipSpawnedObjectAI(level.getGameRules())) {
            // The spawned object could otherwise borrow AI and repeat the effect.
            RandomAI.suppressAutomatic(spawned);
        }
    }

    public static void release(Entity e) {
        if (!e.hasAttached(STATE)) return;
        var state = e.removeAttached(STATE);
        if (state.overlay != null) state.overlay.close();
        if (state.driver != null) state.driver.close();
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
        if (projectile.level() instanceof ServerLevel && (projectile.hasAttached(SOURCE) || hasOverlays(projectile))) {
            projectile.getAttachedOrCreate(STATE).projectileImpactTick = projectile.tickCount;
        }
    }

    public static void tick(Entity e) {
        if (!(e.level() instanceof ServerLevel level)) return;
        if (!(e instanceof Mob) && selectable(e) && (e.hasAttached(SOURCE) || hasOverlays(e))) tickObject(e, level);
        if (AISwapRules.showAiNames(level.getGameRules())) DriverNameTag.sync(e, true);
    }

    private static void tickObject(Entity e, ServerLevel level) {
        try {
            if (expireAI(e)) return;
            if (hasOverlays(e)) {
                var overlay = overlayDriver(e);
                if (overlay != null) {
                    boolean impact = e instanceof Projectile && e.getAttachedOrCreate(STATE).projectileImpactTick == e.tickCount;
                    overlay.tick(!impact);
                    if (hasOverlays(e)) HostMovement.syncDriverMovement(e);
                }
                return;
            }
            // Preserve the velocity set by vanilla when an impact leaves the projectile alive.
            if (!(e instanceof Projectile) || e.getAttachedOrCreate(STATE).projectileImpactTick != e.tickCount) {
                BehaviorDriver driver = objectDriver(e, level);
                if (driver == null) { apply(e, null); return; }
                driver.tick();
            }
            HostMovement.syncDriverMovement(e);
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Restoring entity {} after AI {} failed", e.getUUID(), current(e), ex);
            if (hasOverlays(e)) setOverlays(e, List.of());
            else apply(e, null);
        }
    }
}
