package com.otto.djgun;

import net.minecraft.SharedConstants;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.RandomSupport;

public final class RandomAggro {
    private static final int RANGE = 16;
    private static final long SEED_SALT = 0x4149537761704147L;
    public interface SaveAccess {
        boolean aiswap$hasTemporaryAnger();
    }

    private LivingEntity target;
    private boolean startedNeutralAnger;

    private RandomAggro() {}

    public static RandomAggro tick(Mob mob, Entity host, RandomAggro aggro) {
        if (!(mob.level() instanceof ServerLevel level)) return aggro;
        int chance = AISwapRules.randomAggroChance(level.getGameRules());
        if (chance == 0 || !selected(host, chance) || host.getControllingPassenger() instanceof Player) {
            if (aggro != null) aggro.clear(mob);
            return aggro;
        }

        if (aggro != null && aggro.target != null) {
            if (mob.getTarget() == aggro.target && valid(mob, host, aggro.target)) return aggro;
            aggro.clear(mob);
        }

        // Spread nearby searches across the second, and keep combat started by the mob itself.
        int interval = SharedConstants.TICKS_PER_SECOND;
        if (Math.floorMod(level.getGameTime(), interval) != Math.floorMod(mob.getId(), interval)
            || mob.getTarget() != null) return aggro;

        LivingEntity candidate = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var other : level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(RANGE),
            entity -> valid(mob, host, entity))) {
            double distance = mob.distanceToSqr(other);
            if (distance < nearest && mob.hasLineOfSight(other)) {
                nearest = distance;
                candidate = other;
            }
        }
        if (candidate == null) return aggro;

        boolean startsNeutralAnger = mob instanceof NeutralMob neutral && !neutral.isAngry();
        mob.setTarget(candidate);
        if (mob.getTargetUnchecked() != candidate) return aggro;
        if (aggro == null) aggro = new RandomAggro();
        aggro.target = candidate;
        aggro.startedNeutralAnger = startsNeutralAnger;
        if (hasAttackMemory(mob)) mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, candidate);
        return aggro;
    }

    private static boolean selected(Entity host, int chance) {
        if (chance == 100) return true;
        var id = host.getUUID();
        long roll = RandomSupport.mixStafford13(id.getMostSignificantBits() ^ id.getLeastSignificantBits() ^ SEED_SALT);
        return Long.remainderUnsigned(roll, 100) < chance;
    }

    private static boolean valid(Mob mob, Entity host, LivingEntity other) {
        return other != host && other != mob && other.level() == mob.level() && other.isAlive()
            && mob.distanceToSqr(other) <= RANGE * RANGE && mob.canAttack(other)
            && !(other instanceof Player player && (player.isCreative() || player.isSpectator()))
            && !host.isAlliedTo(other) && !host.isPassengerOfSameVehicle(other)
            && !(host instanceof OwnableEntity ownable && ownable.getOwner() == other)
            && !(other instanceof OwnableEntity ownable && ownable.getOwner() == host);
    }

    private static boolean hasAttackMemory(Mob mob) {
        return mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED);
    }

    private static LivingEntity brainTarget(Mob mob) {
        return hasAttackMemory(mob) ? mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) : null;
    }

    public boolean ownsNeutralAnger(Mob mob) {
        if (!startedNeutralAnger || target == null || !(mob instanceof NeutralMob neutral)
            || mob.getLastHurtByMob() == target) return false;
        var angerTarget = neutral.getPersistentAngerTarget();
        return angerTarget != null && angerTarget.matches(target);
    }

    public void clear(Mob mob) {
        if (target == null) return;
        if (mob instanceof NeutralMob neutral && ownsNeutralAnger(mob)) {
            neutral.setPersistentAngerTarget(null);
            neutral.setPersistentAngerEndTime(-1L);
        }
        LivingEntity oldTarget = target;
        target = null;
        startedNeutralAnger = false;
        if (brainTarget(mob) == oldTarget) mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        if (mob.getTargetUnchecked() == oldTarget) mob.setTarget(null);
    }
}
