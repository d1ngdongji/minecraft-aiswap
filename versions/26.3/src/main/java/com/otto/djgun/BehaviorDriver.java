package com.otto.djgun;

import com.otto.djgun.mixin.ArrowFlightAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.phys.Vec3;

public interface BehaviorDriver {
    double PROJECTILE_TURN_LIMIT = Math.toRadians(12);

    void tick();

    void tickOverlay(OverlayMotion motion, OverlaySource source);

    static boolean moveOverlay(Entity host, Vec3 delta) {
        return move(host, delta);
    }

    interface Gliding {
        boolean aiswap$travelIfGliding();
    }

    static boolean projectileSteeringOnly(Entity host) {
        return host instanceof AbstractHurtingProjectile && host.level() instanceof ServerLevel level
            && AISwapRules.projectileSteeringOnly(level.getGameRules());
    }

    static boolean move(Entity host, Vec3 delta) {
        return move(host, delta, projectileSteeringOnly(host));
    }

    /** Returns true when the host used its native glide and owns the resulting velocity. */
    static boolean move(Entity host, Vec3 delta, boolean projectileSteeringOnly) {
        if (host instanceof Projectile) {
            // Let the next vanilla tick move the projectile and resolve its impacts.
            if (!(host instanceof AbstractArrow arrow) || !((ArrowFlightAccess) arrow).aiswap$isInGround()) {
                host.setDeltaMovement(projectileSteeringOnly ? steer(host.getDeltaMovement(), delta) : delta);
            }
            return false;
        }
        // Wall decorations interpret an external move as a request to break and drop.
        if (host instanceof net.minecraft.world.entity.decoration.BlockAttachedEntity) {
            host.setPos(host.position().add(delta));
        } else {
            if (host instanceof LivingEntity living && (living.hasEffect(MobEffects.SLOW_FALLING)
                || living.hasEffect(MobEffects.LEVITATION) || living.onClimbable())) {
                living.resetFallDistance();
            }
            if (host instanceof Gliding gliding && gliding.aiswap$travelIfGliding()) return true;
            host.move(net.minecraft.world.entity.MoverType.SELF, delta);
        }
        return false;
    }

    private static Vec3 steer(Vec3 velocity, Vec3 movement) {
        Vec3 desired = movement.normalize();
        double speed = velocity.length();
        if (speed < 1.0E-5 || desired.lengthSqr() == 0) return velocity;

        Vec3 heading = velocity.scale(1.0 / speed);
        double alignment = heading.dot(desired);
        double forward = Math.cos(PROJECTILE_TURN_LIMIT);
        if (alignment >= forward) return desired.scale(speed);

        Vec3 sideways = desired.subtract(heading.scale(alignment)).normalize();
        if (sideways.lengthSqr() == 0) {
            // An exact reversal has no unique turn plane. Pick a perpendicular direction to start the turn.
            Vec3 reference = Math.abs(heading.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            sideways = heading.cross(reference).normalize();
        }
        return heading.scale(forward).add(sideways.scale(Math.sin(PROJECTILE_TURN_LIMIT))).scale(speed);
    }

    default void close() {}

    static BehaviorDriver create(Entity host, EntityType<?> type, ServerLevel level) {
        return Guidance.TYPES.contains(type) ? new Guidance(host, type, level) : new MobDriver(host, type, level);
    }
}
