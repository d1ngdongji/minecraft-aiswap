package com.otto.djgun.mixin;

import com.otto.djgun.EntityHosts;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Projectile.class)
abstract class ProjectileImpactMixin {
    @Inject(method = "onHit", at = @At("HEAD"))
    private void aiswap$markBorrowedProjectileImpact(HitResult hit, CallbackInfo ci) {
        EntityHosts.projectileImpact((Projectile) (Object) this);
    }
}
