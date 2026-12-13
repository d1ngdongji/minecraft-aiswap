package com.otto.djgun;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public final class DriverExplosionAnimation {
    private static final float DURATION_TICKS = 12.0F;
    private static final float FADE_TICKS = 8.0F;

    private DriverExplosionAnimation() {}

    /** Plays the creeper detonation animation on the clients tracking this host. */
    public static void play(Entity host) {
        if (host.level() instanceof ServerLevel && !host.isRemoved()) {
            ExplosionAnimationData.setFuse(host, 0.0F);
            ExplosionAnimationData.send(host, new ExplosionAnimationPacket(host.getId()));
        }
    }

    static void received(Entity host) {
        // Anchor the animation to receipt, independently of the server's game clock.
        ExplosionAnimationData.start(host, host.tickCount);
    }

    public static void syncFuse(Entity host, float progress) {
        if (host.level() instanceof ServerLevel && !host.isRemoved()) {
            ExplosionAnimationData.setFuse(host, Mth.clamp(progress, 0.0F, 1.0F));
        }
    }

    public static float fuse(Entity host) {
        return ExplosionAnimationData.fuse(host);
    }

    public static float pulse(Entity host, float partialTicks) {
        Integer started = ExplosionAnimationData.startedAt(host);
        if (started == null) return 0.0F;
        float elapsed = host.tickCount - started + partialTicks;
        return Mth.clamp((DURATION_TICKS - elapsed) / FADE_TICKS, 0.0F, 1.0F);
    }
}
