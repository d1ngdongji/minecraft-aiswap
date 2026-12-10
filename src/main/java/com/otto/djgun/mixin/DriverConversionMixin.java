package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.MobDriver;
import net.minecraft.world.entity.ConversionType;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ConversionType.class)
abstract class DriverConversionMixin {
    // 26.3 called Mob.isPermanentlyInvulnerable() here; 26.1.2 only has the plain isInvulnerable().
    @WrapOperation(method = "convertCommon", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Mob;isInvulnerable()Z"))
    private static boolean aiswap$copyPermanentInvulnerability(Mob source, Operation<Boolean> original) {
        // The hidden donor needs protection, but its conversion result can enter the world.
        return MobDriver.hostFor(source) == null && original.call(source);
    }
}
