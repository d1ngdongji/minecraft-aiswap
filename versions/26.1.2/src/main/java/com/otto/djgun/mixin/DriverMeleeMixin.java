package com.otto.djgun.mixin;

import com.otto.djgun.DriverCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.bee.Bee;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Mob.class, Bee.class})
public abstract class DriverMeleeMixin {
    @Inject(method = "doHurtTarget", at = @At("HEAD"))
    private void aiswap$playMeleeAttack(ServerLevel level, Entity target, CallbackInfoReturnable<Boolean> callback) {
        DriverCombat.attackStarted((Entity) (Object) this);
    }
}
