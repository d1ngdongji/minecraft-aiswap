package com.otto.djgun.mixin;

import com.otto.djgun.DriverWorldEvents;
import com.otto.djgun.MobDriver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IronGolem.class)
public abstract class DriverFlowerEffectsMixin {
    @Inject(method = "aiStep", at = @At("TAIL"))
    private void aiswap$showFlowerOffer(CallbackInfo ci) {
        IronGolem donor = (IronGolem) (Object) this;
        Entity host = MobDriver.hostFor(donor);
        int remaining = donor.getOfferFlowerTick();
        // Native stop sets the timer to zero, so the effect also stops if the offer is cancelled.
        if (host != null && remaining > 0 && remaining < 400 && remaining % 10 == 0 && donor.level() instanceof ServerLevel level) {
            DriverWorldEvents.flower(level, donor, host);
        }
    }
}
