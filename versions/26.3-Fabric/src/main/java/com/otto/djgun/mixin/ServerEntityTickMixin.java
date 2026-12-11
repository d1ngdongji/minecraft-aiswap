package com.otto.djgun.mixin;

import com.otto.djgun.EntityHosts;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerEntityTickMixin {
    @Inject(method = "tickNonPassenger", at = @At("TAIL"))
    private void aiswap$tickBorrowedObjectAi(Entity entity, CallbackInfo ci) {
        EntityHosts.tick(entity);
    }

    @Inject(method = "tickPassenger", at = @At("TAIL"))
    private void aiswap$tickBorrowedPassengerAi(Entity vehicle, Entity passenger, CallbackInfo ci) {
        EntityHosts.tick(passenger);
    }
}
