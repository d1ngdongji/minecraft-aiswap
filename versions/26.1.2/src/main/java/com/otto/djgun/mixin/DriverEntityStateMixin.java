package com.otto.djgun.mixin;

import com.otto.djgun.MobDriver;
import com.otto.djgun.RandomAggro;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.scores.PlayerTeam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class DriverEntityStateMixin {
    @Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
    private void aiswap$useHostPortal(boolean ignorePassenger, CallbackInfoReturnable<Boolean> callback) {
        // Only the tracked host should activate portals.
        if (MobDriver.hostFor((Entity) (Object) this) != null) callback.setReturnValue(false);
    }

    @Inject(method = "teleport", at = @At("HEAD"), cancellable = true)
    private void aiswap$keepSourceInDimension(TeleportTransition transition, CallbackInfoReturnable<Entity> callback) {
        Entity source = (Entity) (Object) this;
        // Cross-dimension teleportation would create and track a copy of the hidden source.
        if (MobDriver.hostFor(source) != null && source.level().dimension() != transition.newLevel().dimension()) {
            callback.setReturnValue(null);
        }
    }

    @Inject(method = "saveWithoutId", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;addAdditionalSaveData(Lnet/minecraft/world/level/storage/ValueOutput;)V",
        shift = At.Shift.AFTER))
    private void aiswap$skipTemporaryAnger(ValueOutput output, CallbackInfo callback) {
        if (this instanceof RandomAggro.SaveAccess access && access.aiswap$hasTemporaryAnger()) {
            output.discard("angry_at");
            output.discard("anger_end_time");
        }
    }

    @Inject(method = "isOnFire", at = @At("HEAD"), cancellable = true)
    private void aiswap$readHostFire(CallbackInfoReturnable<Boolean> callback) {
        Entity host = MobDriver.hostFor((Entity) (Object) this);
        if (host != null) callback.setReturnValue(host.isOnFire());
    }

    @Inject(method = "isInvulnerableToBase", at = @At("HEAD"), cancellable = true)
    private void aiswap$allowBorrowedHitReaction(DamageSource source, CallbackInfoReturnable<Boolean> callback) {
        if (MobDriver.isRelayingHit((Entity) (Object) this, source)) callback.setReturnValue(false);
    }

    @Inject(method = "getTeam", at = @At("HEAD"), cancellable = true)
    private void aiswap$readHostTeam(CallbackInfoReturnable<PlayerTeam> callback) {
        Entity host = MobDriver.hostFor((Entity) (Object) this);
        if (host != null) callback.setReturnValue(host.getTeam());
    }

    @Inject(method = "getVehicle", at = @At("RETURN"), cancellable = true)
    private void aiswap$readHostMount(CallbackInfoReturnable<Entity> callback) {
        Entity host = MobDriver.hostFor((Entity) (Object) this);
        if (host != null && callback.getReturnValue() == null) callback.setReturnValue(host.getVehicle());
    }

    @Inject(method = "getFirstPassenger", at = @At("RETURN"), cancellable = true)
    private void aiswap$readHostRider(CallbackInfoReturnable<Entity> callback) {
        Entity host = MobDriver.hostFor((Entity) (Object) this);
        if (host != null && callback.getReturnValue() == null) callback.setReturnValue(host.getFirstPassenger());
    }

    @Inject(method = "isVehicle", at = @At("RETURN"), cancellable = true)
    private void aiswap$readHostRidden(CallbackInfoReturnable<Boolean> callback) {
        Entity host = MobDriver.hostFor((Entity) (Object) this);
        if (host != null && host.isVehicle()) callback.setReturnValue(true);
    }
}
