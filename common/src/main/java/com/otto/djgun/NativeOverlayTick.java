package com.otto.djgun;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Combines movement before the host resolves collisions, while the real mob runs its AI. */
public final class NativeOverlayTick {
    private static final ThreadLocal<NativeOverlayTick> ACTIVE = new ThreadLocal<>();

    private final Mob host;
    private final OverlayNative settings;
    private final OverlayMotion borrowed;
    private final Vec3 initialVelocity;
    private final Rotation visibleRotation;
    private Runnable beforeMovement;
    private Rotation nativeRotation;
    private boolean passiveTravel;
    private boolean moved;
    private boolean finished;

    NativeOverlayTick(Mob host, OverlayNative settings, OverlayMotion borrowed, Rotation nativeRotation) {
        this(host, settings, borrowed, nativeRotation, null);
    }

    NativeOverlayTick(Mob host, OverlayNative settings, OverlayMotion borrowed, Rotation nativeRotation, Runnable beforeMovement) {
        this.host = host;
        this.settings = settings;
        this.borrowed = borrowed;
        this.initialVelocity = host.getDeltaMovement();
        this.visibleRotation = Rotation.capture(host);
        this.nativeRotation = nativeRotation;
        this.beforeMovement = beforeMovement;
    }

    Rotation run(Runnable tick) {
        NativeOverlayTick previous = ACTIVE.get();
        ACTIVE.set(this);
        try {
            if (nativeRotation != null) nativeRotation.apply(host);
            tick.run();
            finish();
            return nativeRotation;
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    public static void preparePassiveTravel(Entity entity) {
        var frame = activeFor(entity);
        if (frame == null) return;
        frame.passiveTravel = true;
        entity.setDeltaMovement(frame.initialVelocity);
    }

    public static Vec3 movement(Entity entity, Vec3 requested) {
        var frame = activeFor(entity);
        if (frame == null) return requested;
        if (frame.moved) return frame.settings.movement() ? requested : Vec3.ZERO;
        frame.moved = true;
        frame.runBeforeMovement();
        if (!entity.isAlive()) return Vec3.ZERO;
        Vec3 passive = frame.passiveTravel ? requested : frame.initialVelocity;
        Vec3 combined = frame.borrowed.blendNativeMovement(passive, requested, frame.settings.movement());
        if (!combined.equals(requested)) entity.setDeltaMovement(combined);
        return combined;
    }

    public static boolean allowsNativeMovement(Entity entity) {
        var frame = activeFor(entity);
        return frame == null || frame.settings.movement();
    }

    public static void finishDragonMovement(Entity entity) {
        var frame = activeFor(entity);
        if (frame != null) frame.finish();
    }

    private static NativeOverlayTick activeFor(Entity entity) {
        var frame = ACTIVE.get();
        return frame != null && frame.host == entity && !frame.finished && !entity.isPassenger() ? frame : null;
    }

    private void finish() {
        if (finished) return;
        finished = true;
        if (!host.isAlive()) return;
        runBeforeMovement();
        if (!host.isAlive()) return;
        nativeRotation = Rotation.capture(host);
        if (settings.facing()) {
            if (borrowed.hasFacing()) nativeRotation.contributeTo(borrowed);
        } else {
            visibleRotation.apply(host);
        }
        borrowed.applyFacing(host);
        if (!moved && !host.isPassenger()) {
            if (!settings.movement()) host.setDeltaMovement(initialVelocity);
            borrowed.applyFallbackMovement(host);
        }
    }

    private void runBeforeMovement() {
        var tick = beforeMovement;
        beforeMovement = null;
        if (tick != null) tick.run();
    }

    record Rotation(float yaw, float pitch, float headYaw, float bodyYaw) {
        static Rotation capture(Mob host) {
            return new Rotation(host.getYRot(), host.getXRot(), host.getYHeadRot(), host.yBodyRot);
        }

        void apply(Mob host) {
            host.setYRot(yaw);
            host.setXRot(pitch);
            host.setYHeadRot(headYaw);
            host.setYBodyRot(bodyYaw);
        }

        void contributeTo(OverlayMotion motion) {
            motion.face(yaw, pitch, headYaw, bodyYaw);
        }
    }
}
