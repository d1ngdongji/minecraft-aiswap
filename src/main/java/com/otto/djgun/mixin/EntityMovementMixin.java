package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.otto.djgun.MobDriver;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Landing relay for hosts driven by a borrowed AI.
 *
 * <p>The 26.3 original also suppressed client-side movement prediction for hosts
 * ({@code move}/{@code setPosRaw}/{@code setDeltaMovement}/{@code setYRot} cancellation, driven by a
 * synced "server driven" attachment). On this port that gate could freeze ordinary entities when the
 * attachment state was wrong, so it is dropped: the server still owns host motion and the client simply
 * interpolates like it does for any other teleporting entity. Only the landing relay is kept, because
 * the donor's already-resolved collision must not be reported twice.
 */
@Mixin(Entity.class)
abstract class EntityMovementMixin {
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
}
