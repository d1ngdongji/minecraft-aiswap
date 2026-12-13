package com.otto.djgun;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

final class OverlayDriver {
    private final Entity host;
    private final ServerLevel level;
    private final Map<Identifier, BehaviorDriver> drivers = new HashMap<>();
    private NativeOverlayTick.Rotation nativeRotation;
    private boolean closed;

    OverlayDriver(Entity host, ServerLevel level) {
        this.host = host;
        this.level = level;
    }

    void tick(boolean allowMovement) {
        nativeRotation = null;
        var motion = tickSources(OverlayTargets.authority(host)).motion();
        if (!closed && host.isAlive() && !(host.getControllingPassenger() instanceof Player)) {
            motion.apply(host, allowMovement);
        }
    }

    void tickWithNative(Mob mob, OverlayNative settings, Runnable tick) {
        var authority = OverlayTargets.authority(host);
        if (OverlayTargets.NATIVE.equals(authority)) {
            tickNativeAuthority(mob, settings, tick);
            return;
        }
        var sample = tickSources(authority);
        if (!host.isAlive()) return;
        var motion = sample.motion();
        Runnable nativeStep = OverlayTargets.NONE.equals(authority)
            ? tick : () -> OverlayTargets.follow(mob, OverlayTargets.valid(host, sample.target()), tick);
        if (closed || host.getControllingPassenger() instanceof Player) {
            nativeRotation = null;
            nativeStep.run();
        } else {
            var nextRotation = new NativeOverlayTick(mob, settings, motion, nativeRotation).run(nativeStep);
            nativeRotation = settings.facing() && !motion.hasFacing() ? null : nextRotation;
        }
    }

    private void tickNativeAuthority(Mob mob, OverlayNative settings, Runnable tick) {
        var motion = new OverlayMotion(host);
        // Native targeting runs before travel. Sample the followers before committing the shared movement.
        Runnable followers = () -> tickSources(OverlayTargets.NATIVE, motion);
        if (host.getControllingPassenger() instanceof Player) {
            nativeRotation = null;
            tick.run();
            followers.run();
        } else {
            var nextRotation = new NativeOverlayTick(mob, settings, motion, nativeRotation, followers).run(tick);
            nativeRotation = settings.facing() && !motion.hasFacing() ? null : nextRotation;
        }
        if (!closed && host.isAlive()) {
            var target = OverlayTargets.attackTarget(host, mob);
            for (var driver : drivers.values()) {
                if (driver instanceof MobDriver follower) follower.synchronizeAttackTarget(target);
            }
        }
    }

    void forgetNativeRotation() {
        nativeRotation = null;
    }

    private record Sample(OverlayMotion motion, LivingEntity target) {}

    private Sample tickSources(String authority) {
        return tickSources(authority, new OverlayMotion(host));
    }

    private Sample tickSources(String authority, OverlayMotion motion) {
        var sources = EntityHosts.overlays(host);
        LivingEntity target = null;
        if (OverlayTargets.NATIVE.equals(authority) && host instanceof Mob mob) {
            target = OverlayTargets.attackTarget(host, mob);
        } else if (!OverlayTargets.NONE.equals(authority)) {
            var leader = sources.stream().filter(source -> source.id().toString().equals(authority)).findFirst().orElse(null);
            if (leader != null) {
                var driver = tickSource(leader, motion, false, null);
                if (driver instanceof MobDriver mob) target = mob.attackTarget();
                else if (driver instanceof Guidance guidance) target = guidance.attackTarget();
            }
        }
        for (var source : sources) {
            if (closed || !host.isAlive()) break;
            if (!source.id().toString().equals(authority)) {
                tickSource(source, motion, !OverlayTargets.NONE.equals(authority), OverlayTargets.valid(host, target));
            }
        }
        return new Sample(motion, target);
    }

    private BehaviorDriver tickSource(OverlaySource source, OverlayMotion motion, boolean follow, LivingEntity target) {
        try {
            var driver = driver(source);
            if (driver == null) {
                LogUtils.getLogger().warn("Removing unavailable overlay AI {} from {}", source.id(), host.getUUID());
                remove(source);
            } else if (follow && driver instanceof MobDriver mob) {
                mob.followAttackTarget(target, () -> mob.tickOverlay(motion, source));
            } else if (follow && driver instanceof Guidance guidance) {
                guidance.followAttackTarget(motion, source, target);
            } else {
                driver.tickOverlay(motion, source);
            }
            return driver;
        } catch (RuntimeException ex) {
            failed(source, ex);
            return null;
        }
    }

    <T> T dispatch(T fallback, Function<MobDriver, T> event, BinaryOperator<T> merge, Predicate<T> consumed) {
        T result = fallback;
        for (var source : EntityHosts.overlays(host)) {
            if (closed || !host.isAlive()) break;
            try {
                if (driver(source) instanceof MobDriver mob) {
                    result = merge.apply(result, event.apply(mob));
                    if (consumed.test(result)) break;
                }
            } catch (RuntimeException ex) {
                failed(source, ex);
            }
        }
        return result;
    }

    private BehaviorDriver driver(OverlaySource source) {
        return drivers.computeIfAbsent(source.id(), id -> {
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
            if (type == null || !MobCatalog.types(level).contains(type)) return null;
            return Guidance.TYPES.contains(type) ? new Guidance(host, type, level) : new MobDriver(host, type, level, id);
        });
    }

    private void failed(OverlaySource source, RuntimeException ex) {
        LogUtils.getLogger().warn("Removing failed overlay AI {} from {}", source.id(), host.getUUID(), ex);
        remove(source);
    }

    private void remove(OverlaySource source) {
        EntityHosts.setOverlays(host, EntityHosts.overlays(host).stream().filter(entry -> !entry.id().equals(source.id())).toList());
    }

    void retain(List<OverlaySource> sources) {
        var iterator = drivers.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            if (sources.stream().anyMatch(source -> source.id().equals(entry.getKey()))) continue;
            var driver = entry.getValue();
            iterator.remove();
            close(driver);
        }
    }

    void close() {
        closed = true;
        var active = List.copyOf(drivers.values());
        drivers.clear();
        active.forEach(OverlayDriver::close);
    }

    private static void close(BehaviorDriver driver) {
        try {
            driver.close();
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Error stopping overlay AI source", ex);
        }
    }
}
