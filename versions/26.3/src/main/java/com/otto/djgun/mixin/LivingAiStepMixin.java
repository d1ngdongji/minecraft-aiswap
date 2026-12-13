package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.otto.djgun.BehaviorDriver;
import com.otto.djgun.TestSubject;
import com.otto.djgun.EntityHosts;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class LivingAiStepMixin extends Entity implements BehaviorDriver.Gliding {
    @Shadow protected abstract void removeFrost();
    @Shadow protected abstract void tryAddFrost();
    @Shadow protected abstract void pushEntities();
    @Shadow protected abstract void updateFallFlying();
    @Shadow protected abstract boolean shouldTravelInFluid(FluidState fluidState);
    @Shadow private void travelFallFlying(Vec3 input) { throw new AssertionError(); }

    @Unique private boolean aiswap$checkingHostCramming;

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
        if (!(entity.level() instanceof ServerLevel level)
            || !(entity instanceof TestSubject subject) || !subject.aiswap$tickDriver()) return true;

        if (entity instanceof Bee bee) {
            BeeWaterAccess water = (BeeWaterAccess) bee;
            int submerged = bee.isInWater() ? water.aiswap$getUnderWaterTicks() + 1 : 0;
            water.aiswap$setUnderWaterTicks(submerged);
            if (submerged > 20) bee.hurtServer(level, damageSources().drown(), 1.0F);
        }

        // Keep the body's environment checks from LivingEntity.aiStep when the driver moves it.
        applyEffectsFromBlocks();
        if (!isInPowderSnow || !canFreeze()) {
            setTicksFrozen(Math.max(0, getTicksFrozen() - 2));
        }
        removeFrost();
        tryAddFrost();
        if (tickCount % 40 == 0 && isFullyFrozen() && canFreeze()) {
            entity.hurtServer(level, damageSources().freeze(), 1.0F);
        }
        // Retain the vanilla cramming check without running the host type's contact behavior.
        aiswap$checkingHostCramming = true;
        try {
            pushEntities();
        } finally {
            aiswap$checkingHostCramming = false;
        }
        if (entity.isSensitiveToWater() && isInWaterOrRain()) {
            entity.hurtServer(level, damageSources().drown(), 1.0F);
        }
        if (entity instanceof SnowGolem && level.environmentAttributes().getValue(EnvironmentAttributes.SNOW_GOLEM_MELTS, position())) {
            entity.hurtServer(level, damageSources().onFire(), 1.0F);
        }
        return false;
    }

    @WrapWithCondition(method = "pushEntities", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;doPush(Lnet/minecraft/world/entity/Entity;)V"))
    private boolean aiswap$useNativePush(LivingEntity entity, Entity other) {
        return !aiswap$checkingHostCramming;
    }

    @Override
    public boolean aiswap$travelIfGliding() {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!(entity instanceof TestSubject) || !entity.isFallFlying()) return false;
        updateFallFlying();
        if (!entity.isFallFlying() || shouldTravelInFluid(level().getFluidState(blockPosition()))) return false;
        travelFallFlying(Vec3.ZERO);
        return true;
    }
}
