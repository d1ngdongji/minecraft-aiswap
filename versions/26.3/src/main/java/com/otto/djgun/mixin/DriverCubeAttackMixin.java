package com.otto.djgun.mixin;

import com.otto.djgun.DriverCombat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractCubeMob.class)
public abstract class DriverCubeAttackMixin {
    @Inject(method = "dealDamage", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private void aiswap$contactAttack(LivingEntity target, CallbackInfo callback) {
        DriverCombat.attackStarted((Entity) (Object) this);
    }
}
