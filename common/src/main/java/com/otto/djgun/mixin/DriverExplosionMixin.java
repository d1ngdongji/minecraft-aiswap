package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.DriverExplosionAnimation;
import com.otto.djgun.common.DriverExplosionAccess;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerExplosion.class)
abstract class DriverExplosionMixin implements DriverExplosionAccess {
    @Shadow public abstract Entity getDirectSourceEntity();
    @Unique private boolean aiswap$selfDamage;

    @Override
    public void aiswap$allowSelfDamage() {
        aiswap$selfDamage = true;
    }

    @Inject(method = "explode()I", at = @At("HEAD"))
    private void aiswap$playHostAnimation(CallbackInfoReturnable<Integer> callback) {
        if (aiswap$selfDamage) DriverExplosionAnimation.play(getDirectSourceEntity());
    }

    @WrapOperation(method = "hurtEntities*", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> aiswap$includeExplodingHost(ServerLevel level, Entity source, AABB bounds, Operation<List<Entity>> original) {
        List<Entity> targets = original.call(level, source, bounds);
        // The vanilla query excludes its source, and the borrowed AI also hides its host from queries.
        if (aiswap$selfDamage && source.isAlive() && bounds.intersects(source.getBoundingBox())) {
            targets.add(source);
        }
        return targets;
    }

    // 26.3 checks friendly fire during blast damage. Self-damage is independent of team membership.
    @WrapOperation(method = "hurtEntities*", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;doTeamsAllowDamage(Lnet/minecraft/world/entity/Entity;)Z"), require = 0)
    private boolean aiswap$allowHostSelfDamage(Entity source, Entity target, Operation<Boolean> original) {
        return aiswap$selfDamage && source == target || original.call(source, target);
    }
}
