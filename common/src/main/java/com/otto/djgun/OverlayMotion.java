package com.otto.djgun;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

final class OverlayMotion {
    final Vec3 startPosition;
    final Vec3 startVelocity;
    final boolean startOnGround;
    private Vec3 movement = Vec3.ZERO;
    private Vec3 velocity = Vec3.ZERO;
    private int moves;
    private final MeanAngle yaw = new MeanAngle();
    private final MeanAngle headYaw = new MeanAngle();
    private final MeanAngle bodyYaw = new MeanAngle();
    private double pitch;
    private int looks;
    private boolean aggressive;

    OverlayMotion(Entity host) {
        startPosition = host.position();
        startVelocity = host.getDeltaMovement();
        startOnGround = host.onGround();
    }

    void move(Vec3 delta, Vec3 nextVelocity) {
        if (delta.lengthSqr() < 1.0E-12 && nextVelocity.lengthSqr() < 1.0E-12) return;
        movement = movement.add(delta);
        velocity = velocity.add(nextVelocity);
        moves++;
    }

    void face(float yaw, float pitch, float headYaw, float bodyYaw) {
        this.yaw.add(yaw);
        this.headYaw.add(headYaw);
        this.bodyYaw.add(bodyYaw);
        this.pitch += pitch;
        looks++;
    }

    void markAggressive() {
        aggressive = true;
    }

    Vec3 blendNativeMovement(Vec3 passive, Vec3 nativeMovement, boolean includeNative) {
        if (moves == 0) return includeNative ? nativeMovement : passive;
        if (!includeNative || nativeMovement.lengthSqr() < 1.0E-12) return movement.scale(1.0 / moves);
        return movement.add(nativeMovement).scale(1.0 / (moves + 1));
    }

    boolean hasFacing() {
        return looks > 0;
    }

    void applyFallbackMovement(Entity host) {
        if (moves == 0 || host.isPassenger()) return;
        host.setDeltaMovement(velocity.scale(1.0 / moves));
        host.move(MoverType.SELF, movement.scale(1.0 / moves));
    }

    void apply(Entity host, boolean allowMovement) {
        if (host instanceof Mob mob) mob.setAggressive(aggressive);
        applyFacing(host);
        if (!allowMovement || host.isPassenger()) return;
        if (moves == 0) {
            // A borrowed mob skips native aiStep, including its normal travel call.
            if (host instanceof Mob mob) mob.travel(Vec3.ZERO);
            return;
        }

        boolean gliding = BehaviorDriver.moveOverlay(host, movement.scale(1.0 / moves));
        if (!gliding && host instanceof Mob) host.setDeltaMovement(velocity.scale(1.0 / moves));
    }

    void applyFacing(Entity host) {
        if (looks > 0) {
            host.setYRot(yaw.angle(host.getYRot()));
            host.setXRot((float) (pitch / looks));
            host.setYHeadRot(headYaw.angle(host.getYHeadRot()));
            host.setYBodyRot(bodyYaw.angle(host instanceof LivingEntity living ? living.yBodyRot : host.getYRot()));
        }
    }

    private static final class MeanAngle {
        private double sin;
        private double cos;

        void add(float angle) {
            double radians = Math.toRadians(angle);
            sin += Math.sin(radians);
            cos += Math.cos(radians);
        }

        float angle(float previous) {
            if (Math.hypot(sin, cos) < 1.0E-6) return previous;
            return (float) Math.toDegrees(Math.atan2(sin, cos));
        }
    }
}
