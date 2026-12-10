package com.otto.djgun.mixin;

import com.otto.djgun.MobDriver;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Vex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Vex.class)
public abstract class DriverVexMixin {
    @Shadow private EntityReference<LivingEntity> owner;

    @Inject(method = "setOwner", at = @At("HEAD"), cancellable = true)
    private void aiswap$transferSummoner(Mob summoner, CallbackInfo ci) {
        Entity host = MobDriver.hostFor(summoner);
        if (host == null) return;
        owner = host instanceof LivingEntity living ? EntityReference.of(living) : null;
        if (!(host instanceof Mob) && summoner.getTarget() != null) {
            ((Vex) (Object) this).setTarget(summoner.getTarget());
        }
        ci.cancel();
    }
}
