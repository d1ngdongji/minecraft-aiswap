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

/** Landing relay for hosts driven by a borrowed AI. */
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
