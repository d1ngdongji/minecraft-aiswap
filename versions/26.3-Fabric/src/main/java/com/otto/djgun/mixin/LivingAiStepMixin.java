package com.otto.djgun.mixin;

import com.otto.djgun.TestSubject;
import com.otto.djgun.EntityHosts;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class LivingAiStepMixin extends Entity {
    protected LivingAiStepMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;aiStep()V"))
    private void aiswap$runBodyAndOverlays(LivingEntity entity, Operation<Void> original) {
        if (entity instanceof Mob mob && EntityHosts.keepsNativeAi(mob)
            && EntityHosts.tickNativeOverlay(mob, () -> original.call(entity))) return;
        if (aiswap$useBodyAi(entity)) original.call(entity);
    }

    @Unique
    private boolean aiswap$useBodyAi(LivingEntity entity) {
        if (entity instanceof EnderDragon) return true;
        // The Warden's native Brain owns both transitions and their damage immunity.
        // A loaded Warden can still be emerging in its Brain before the pose is restored.
        if (entity instanceof Warden warden && (warden.hasPose(Pose.EMERGING) || warden.hasPose(Pose.DIGGING)
            || warden.getBrain().hasMemoryValue(MemoryModuleType.IS_EMERGING))) return true;
        if (!(entity instanceof TestSubject subject) || !subject.aiswap$tickDriver()) return true;

        // Vanilla normally checks fire, lava and extinguishing along the movement path in aiStep.
        applyEffectsFromBlocks();
        return false;
    }
}
