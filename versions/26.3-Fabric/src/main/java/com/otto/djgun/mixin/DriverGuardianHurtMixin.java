package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.MobDriver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Guardian;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Guardian.class)
abstract class DriverGuardianHurtMixin {
    @WrapOperation(method = "hurtServer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean aiswap$reflectOnce(LivingEntity attacker, ServerLevel level, DamageSource source, float damage,
        Operation<Boolean> original) {
        // A Guardian or Elder Guardian body already ran this same retaliation check.
        return !(MobDriver.hostFor((Guardian) (Object) this) instanceof Guardian)
            && original.call(attacker, level, source, damage);
    }
}
