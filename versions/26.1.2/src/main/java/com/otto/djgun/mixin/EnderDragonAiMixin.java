package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.otto.djgun.TestSubject;
import com.otto.djgun.NativeOverlayTick;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragon.class)
abstract class EnderDragonAiMixin {
    @Inject(method = "aiStep", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;applyEffectsFromBlocks()V"))
    private void aiswap$finishOverlayBeforeMovingParts(CallbackInfo callback) {
        NativeOverlayTick.finishDragonMovement((EnderDragon) (Object) this);
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void aiswap$tickBorrowedAi(CallbackInfo callback, @Share("borrowedAi") LocalBooleanRef borrowedAi) {
        EnderDragon dragon = (EnderDragon) (Object) this;
        // Vanilla positions the parts after movement and owns the flight to the death podium.
        if (!dragon.isDeadOrDying() && dragon.getPhaseManager().getCurrentPhase().getPhase() != EnderDragonPhase.DYING) {
            borrowedAi.set(((TestSubject) dragon).aiswap$tickDriver());
        }
    }

    @WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/boss/enderdragon/phases/DragonPhaseInstance;doServerTick(Lnet/minecraft/server/level/ServerLevel;)V"))
    private boolean aiswap$tickNativePhase(DragonPhaseInstance phase, ServerLevel level,
                                         @Share("borrowedAi") LocalBooleanRef borrowedAi) {
        return !borrowedAi.get();
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/boss/enderdragon/phases/DragonPhaseInstance;getFlyTargetLocation()Lnet/minecraft/world/phys/Vec3;"))
    private @Nullable Vec3 aiswap$nativeFlyTarget(DragonPhaseInstance phase, Operation<Vec3> original,
                                                 @Share("borrowedAi") LocalBooleanRef borrowedAi) {
        return borrowedAi.get() ? null : original.call(phase);
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;checkWalls(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean aiswap$checkWalls(EnderDragon dragon, ServerLevel level, AABB bounds, Operation<Boolean> original,
                                    @Share("borrowedAi") LocalBooleanRef borrowedAi) {
        return !borrowedAi.get() && original.call(dragon, level, bounds);
    }

    /**
     * Suppresses the dragon's native wing/head/neck contact damage while a borrowed AI flies the body.
     * 26.1.2 guards that block with {@code hurtTime == 0}; making the value non-zero when borrowed AI is
     * active skips it, which is what 26.3 did through {@code wasHurtRecently()}.
     */
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "FIELD",
        target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;hurtTime:I"))
    private int aiswap$suppressNativeContactAttacks(int hurtTime, @Share("borrowedAi") LocalBooleanRef borrowedAi) {
        return borrowedAi.get() ? Math.max(hurtTime, 1) : hurtTime;
    }
}
