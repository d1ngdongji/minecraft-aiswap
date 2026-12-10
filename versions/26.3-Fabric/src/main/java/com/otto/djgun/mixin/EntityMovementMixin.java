package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.otto.djgun.HostMovement;
import com.otto.djgun.MobDriver;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMovementMixin implements HostMovement.ClientTick {
    @Unique private boolean aiswap$suppressPrediction;
    @Unique private InterpolationHandler aiswap$serverInterpolation;

    @Override
    public void aiswap$tickWithoutPrediction(Runnable tick) {
        boolean previous = aiswap$suppressPrediction;
        aiswap$suppressPrediction = true;
        try {
            tick.run();
        } finally {
            aiswap$suppressPrediction = previous;
        }
    }

    @WrapOperation(method = "rideTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void aiswap$tickPassenger(Entity entity, Operation<Void> original) {
        if (entity.level().isClientSide() && HostMovement.isServerDriven(entity)) {
            aiswap$tickWithoutPrediction(() -> original.call(entity));
        } else {
            original.call(entity);
        }
    }

    @Inject(method = "canSimulateMovement", at = @At("HEAD"), cancellable = true)
    private void aiswap$disableClientSimulation(CallbackInfoReturnable<Boolean> ci) {
        Entity entity = (Entity) (Object) this;
        if (entity.level().isClientSide() && HostMovement.isServerDriven(entity)) ci.setReturnValue(false);
    }

    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void aiswap$skipClientMovement(MoverType moverType, Vec3 movement, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (entity.level().isClientSide() && HostMovement.isServerDriven(entity)) ci.cancel();
    }

    @WrapWithCondition(method = "move", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;checkFallDamage(DZLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V"))
    private boolean aiswap$checkHostLanding(Entity entity, double actualY, boolean onGround, BlockState state,
                                           BlockPos pos, @Local(argsOnly = true) Vec3 requested) {
        double blockedDescent = onGround ? actualY - requested.y : 0.0;
        if (!MobDriver.captureFallCollision(entity, blockedDescent) || !onGround) return true;

        // The donor has already collided. The host handles the landing and block effects.
        entity.resetFallDistance();
        return false;
    }

    // Some entities advance directly with setPosRaw, such as a returning trident.
    @Inject(method = "setPosRaw", at = @At("HEAD"), cancellable = true)
    private void aiswap$skipPredictedPosition(double x, double y, double z, CallbackInfo ci) {
        if (aiswap$suppressPrediction) ci.cancel();
    }

    @Inject(method = {"setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V", "addDeltaMovement"},
        at = @At("HEAD"), cancellable = true)
    private void aiswap$skipPredictedVelocity(Vec3 movement, CallbackInfo ci) {
        if (aiswap$suppressPrediction) ci.cancel();
    }

    @Inject(method = {"setYRot", "setXRot"}, at = @At("HEAD"), cancellable = true)
    private void aiswap$skipPredictedRotation(float rotation, CallbackInfo ci) {
        if (aiswap$suppressPrediction) ci.cancel();
    }

    @WrapOperation(method = {"getInterpolation", "isInterpolating", "getClientPosition", "getClientPositionAndRotation",
        "moveOrInterpolateTo(Lnet/minecraft/world/entity/PositionPath;FFZ)V"},
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;interpolationHandler:Lnet/minecraft/world/entity/InterpolationHandler;"))
    private InterpolationHandler aiswap$interpolateServerMovement(Entity entity, Operation<InterpolationHandler> original) {
        InterpolationHandler nativeInterpolation = original.call(entity);
        if (!entity.level().isClientSide() || !HostMovement.isServerDriven(entity)) {
            aiswap$serverInterpolation = null;
            return nativeInterpolation;
        }
        if (aiswap$serverInterpolation == null) {
            nativeInterpolation.cancel();
            aiswap$serverInterpolation = LinearInterpolationHandler.create(entity, 1);
        }
        return aiswap$serverInterpolation;
    }
}
