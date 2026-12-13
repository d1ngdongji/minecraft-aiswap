package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.otto.djgun.DriverExplosionAnimation;
import com.otto.djgun.MobDriver;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Creeper.class)
abstract class DriverCreeperMixin extends Monster {
    @Shadow @Final private static EntityDataAccessor<Boolean> DATA_IS_IGNITED;
    @Shadow private int oldSwell;
    @Shadow private int swell;

    protected DriverCreeperMixin(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void aiswap$syncFuseAnimation(CallbackInfo callback) {
        Creeper source = (Creeper) (Object) this;
        Entity host = MobDriver.hostFor(source);
        if (host != null && host.isAlive() && !source.isRemoved()) {
            DriverExplosionAnimation.syncFuse(host, source.getSwelling(1.0F));
        }
    }

    @WrapWithCondition(method = "explodeCreeper", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/monster/Creeper;discard()V"))
    private boolean aiswap$resetFuseIfHostSurvived(Creeper source) {
        Entity host = MobDriver.hostFor(source);
        if (host == null || !host.isAlive() || source.isRemoved()) return true;

        dead = false;
        oldSwell = 0;
        swell = 0;
        source.setSwellDir(-1);
        entityData.set(DATA_IS_IGNITED, false);
        return false;
    }
}
