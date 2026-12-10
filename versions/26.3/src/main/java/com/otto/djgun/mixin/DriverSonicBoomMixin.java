package com.otto.djgun.mixin;

import com.otto.djgun.DriverCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.warden.SonicBoom;
import net.minecraft.world.entity.monster.warden.Warden;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SonicBoom.class)
public abstract class DriverSonicBoomMixin {
    @Inject(method = "lambda$tick$2", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/damagesource/DamageSources;sonicBoom(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/damagesource/DamageSource;"))
    private static void aiswap$sonicBoomReleased(Warden body, ServerLevel level, LivingEntity target, CallbackInfo callback) {
        DriverCombat.projectileReleased(body);
    }
}
