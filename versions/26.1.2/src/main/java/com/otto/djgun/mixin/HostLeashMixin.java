package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.HostEvents;
import com.otto.djgun.MobDriver;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Leashable.class)
interface HostLeashMixin {
    @WrapOperation(method = "tickLeash", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Leashable;closeRangeLeashBehaviour(Lnet/minecraft/world/entity/Entity;)V"))
    private static void aiswap$closeLeash(Leashable body, Entity holder, Operation<Void> original) {
        original.call(body, holder);
        HostEvents.leashMovement((Entity) body, true);
    }

    @WrapOperation(method = "tickLeash", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Leashable;leashTooFarBehaviour()V"))
    private static void aiswap$farLeash(Leashable body, Operation<Void> original) {
        original.call(body);
        HostEvents.leashMovement((Entity) body, false);
    }

    @Inject(method = "isLeashed", at = @At("HEAD"), cancellable = true)
    private void aiswap$isLeashed(CallbackInfoReturnable<Boolean> callback) {
        if (MobDriver.hostFor((Entity) (Object) this) instanceof Leashable body) callback.setReturnValue(body.isLeashed());
    }

    @Inject(method = "mayBeLeashed", at = @At("HEAD"), cancellable = true)
    private void aiswap$mayBeLeashed(CallbackInfoReturnable<Boolean> callback) {
        if (MobDriver.hostFor((Entity) (Object) this) instanceof Leashable body) callback.setReturnValue(body.mayBeLeashed());
    }

    @Inject(method = "getLeashHolder()Lnet/minecraft/world/entity/Entity;", at = @At("HEAD"), cancellable = true)
    private void aiswap$leashHolder(CallbackInfoReturnable<Entity> callback) {
        if (MobDriver.hostFor((Entity) (Object) this) instanceof Leashable body) callback.setReturnValue(body.getLeashHolder());
    }
}
