package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.NativeOverlayTick;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class NativeOverlayTravelMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;travel(Lnet/minecraft/world/phys/Vec3;)V"))
    private void aiswap$travelWithOverlay(LivingEntity host, Vec3 input, Operation<Void> original) {
        if (NativeOverlayTick.allowsNativeMovement(host)) {
            original.call(host, input);
            return;
        }

        NativeOverlayTick.preparePassiveTravel(host);
        boolean jumping = host.isJumping();
        host.setJumping(false);
        try {
            original.call(host, Vec3.ZERO);
        } finally {
            host.setJumping(jumping);
        }
    }

    @Inject(method = "randomTeleport", at = @At("HEAD"), cancellable = true)
    private void aiswap$checkNativeTeleport(CallbackInfoReturnable<Boolean> result) {
        if (!NativeOverlayTick.allowsNativeMovement((LivingEntity) (Object) this)) result.setReturnValue(false);
    }
}
