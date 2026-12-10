package com.otto.djgun.mixin;

import com.otto.djgun.DriverCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.ChargeAttack;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChargeAttack.class)
public abstract class DriverChargeAttackMixin {
    @Inject(method = "dealDamageToTarget", at = @At("HEAD"))
    private void aiswap$chargeHit(ServerLevel level, Animal body, LivingEntity target, CallbackInfo callback) {
        DriverCombat.attackStarted(body);
    }
}
