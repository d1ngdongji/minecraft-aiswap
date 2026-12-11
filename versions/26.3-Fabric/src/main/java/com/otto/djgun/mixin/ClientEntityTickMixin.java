package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.HostMovement;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
abstract class ClientEntityTickMixin {
    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void aiswap$tickWithoutMovementPrediction(Entity entity, Operation<Void> original) {
        if (HostMovement.isServerDriven(entity)) {
            ((HostMovement.ClientTick) entity).aiswap$tickWithoutPrediction(() -> original.call(entity));
        } else {
            original.call(entity);
        }
    }
}
