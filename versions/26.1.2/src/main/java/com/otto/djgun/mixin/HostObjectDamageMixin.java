package com.otto.djgun.mixin;

import com.otto.djgun.HostEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ArmorStand.class, ItemEntity.class, VehicleEntity.class})
abstract class HostObjectDamageMixin {
    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void aiswap$copyAcceptedHit(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValueZ()) HostEvents.hurt((Entity) (Object) this, source, damage);
    }
}
