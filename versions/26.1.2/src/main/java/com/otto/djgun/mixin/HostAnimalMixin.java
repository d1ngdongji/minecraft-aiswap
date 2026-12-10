package com.otto.djgun.mixin;

import com.otto.djgun.MobDriver;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Animal.class)
abstract class HostAnimalMixin {
    @Inject(method = "getLoveCause", at = @At("HEAD"), cancellable = true)
    private void aiswap$inheritFeeder(CallbackInfoReturnable<ServerPlayer> callback) {
        Animal donor = (Animal) (Object) this;
        if (MobDriver.usesHostLove(donor) && MobDriver.hostFor(donor) instanceof Animal body) {
            callback.setReturnValue(body.getLoveCause());
        }
    }
}
