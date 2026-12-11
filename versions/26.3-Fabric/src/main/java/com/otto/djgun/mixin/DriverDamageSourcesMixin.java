package com.otto.djgun.mixin;

import com.otto.djgun.MobDriver;
import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DamageSource.class)
public abstract class DriverDamageSourcesMixin {
    @Shadow @Final @Mutable private Entity directEntity;
    @Shadow @Final @Mutable private Entity causingEntity;
    @Unique private boolean aiswap$redirectedDirectSource;
    @Unique private ItemStack aiswap$donorWeapon;
    @Unique private Vec3 aiswap$donorPosition;

    @Inject(method = "<init>(Lnet/minecraft/core/Holder;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)V",
        at = @At("RETURN"))
    private void aiswap$attributeDamage(Holder<DamageType> type, Entity direct, Entity cause, Vec3 position, CallbackInfo ci) {
        Entity directHost = MobDriver.hostFor(direct);
        Entity causeHost = MobDriver.hostFor(cause);
        if (directHost != null) {
            directEntity = directHost;
            aiswap$redirectedDirectSource = true;
            aiswap$donorWeapon = direct.getWeaponItem();
            if (position == null) aiswap$donorPosition = direct.position();
        }
        if (causeHost != null) causingEntity = causeHost;
    }

    @Inject(method = "getWeaponItem", at = @At("HEAD"), cancellable = true)
    private void aiswap$keepSourceWeapon(CallbackInfoReturnable<ItemStack> cir) {
        if (aiswap$redirectedDirectSource) cir.setReturnValue(aiswap$donorWeapon);
    }

    @Inject(method = "getSourcePosition", at = @At("HEAD"), cancellable = true)
    private void aiswap$keepHitOrigin(CallbackInfoReturnable<Vec3> cir) {
        if (aiswap$donorPosition != null) cir.setReturnValue(aiswap$donorPosition);
    }
}
