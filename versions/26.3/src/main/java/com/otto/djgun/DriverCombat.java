package com.otto.djgun;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.monster.creaking.Creaking;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.component.SwingAnimation;

public final class DriverCombat {
    private LivingEntity.SwingDescription swing;
    private boolean melee;
    private boolean release;

    public interface AnimationAccess {
        DriverCombat aiswap$combat();
        void aiswap$animateSwing(InteractionHand hand, SwingAnimation animation, int duration);
    }

    public static void swung(LivingEntity donor, LivingEntity.SwingDescription swing) {
        if (MobDriver.hostFor(donor) instanceof LivingEntity) {
            ((AnimationAccess) donor).aiswap$combat().swing = swing;
        }
    }

    public static void attackStarted(Entity donor) {
        if (donor instanceof LivingEntity living && MobDriver.hostFor(donor) != null) {
            ((AnimationAccess) living).aiswap$combat().melee = true;
        }
    }

    public static void projectileReleased(Entity donor) {
        if (donor instanceof LivingEntity living && MobDriver.hostFor(donor) != null) {
            ((AnimationAccess) living).aiswap$combat().release = true;
        }
    }

    public static void flush(LivingEntity donor) {
        DriverCombat pending = ((AnimationAccess) donor).aiswap$combat();
        try {
            Entity host = MobDriver.hostFor(donor);
            if (host != null && host.level() instanceof ServerLevel level) {
                if (host instanceof LivingEntity living) {
                    pending.play(living, level);
                } else if (pending.melee || pending.release) {
                    level.sendParticles(pending.melee ? ParticleTypes.SWEEP_ATTACK : ParticleTypes.POOF,
                        host.getX(), host.getY(0.55), host.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                }
            }
        } finally {
            pending.swing = null;
            pending.melee = false;
            pending.release = false;
        }
    }

    private void play(LivingEntity host, ServerLevel level) {
        // These bodies have a dedicated attack animation. An ordinary swing, such as door breaking, does not trigger it.
        if (melee && (host instanceof IronGolem || host instanceof Ravager || host instanceof Warden
                || host instanceof Creaking || host instanceof Hoglin || host instanceof Zoglin)) {
            level.broadcastEntityEvent(host, EntityEvent.START_ATTACKING);
        } else if (swing != null) {
            ((AnimationAccess) host).aiswap$animateSwing(swing.hand(), swing.animation(), swing.durationTicks());
        } else if (melee || release) {
            SwingAnimation animation = SwingAnimation.DEFAULT;
            ((AnimationAccess) host).aiswap$animateSwing(InteractionHand.MAIN_HAND, animation, animation.duration());
        }
    }
}
