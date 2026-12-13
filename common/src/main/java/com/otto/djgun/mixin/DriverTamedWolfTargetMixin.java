package com.otto.djgun.mixin;

import com.otto.djgun.MobDriver;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TamableAnimal.class)
abstract class DriverTamedWolfTargetMixin {
    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void aiswap$excludeHostFromTamedWolfTargets(LivingEntity target, CallbackInfoReturnable<Boolean> callback) {
        // The owner's combat memory supplies targets directly, bypassing the world query filter.
        if ((Object) this instanceof Wolf wolf && wolf.isTame() && MobDriver.hostFor(wolf) == target) {
            callback.setReturnValue(false);
        }
    }
}
