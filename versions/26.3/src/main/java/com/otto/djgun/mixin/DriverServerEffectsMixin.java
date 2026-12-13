package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.DriverWorldEvents;
import com.otto.djgun.MobDriver;
import com.otto.djgun.common.DriverExplosionAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class DriverServerEffectsMixin {
    @Inject(method = "broadcastEntityEvent", at = @At("HEAD"), cancellable = true)
    private void aiswap$showEventOnHost(Entity entity, byte event, CallbackInfo ci) {
        Entity host = MobDriver.hostFor(entity);
        if (host == null) return;
        MobDriver.captureAnimationCue(entity, event);
        DriverWorldEvents.entityEvent((ServerLevel) (Object) this, entity, host, event);
        ci.cancel();
    }

    @ModifyVariable(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
        at = @At("HEAD"), argsOnly = true, index = 2)
    private Entity aiswap$playTrackedSound(Entity source) {
        Entity host = MobDriver.hostFor(source);
        return host == null ? source : host;
    }

    @ModifyVariable(method = "gameEvent", at = @At("HEAD"), argsOnly = true)
    private GameEvent.Context aiswap$attributeVibration(GameEvent.Context context) {
        Entity host = MobDriver.hostFor(context.sourceEntity());
        return host == null ? context : GameEvent.Context.of(host, context.affectedState());
    }

    @WrapOperation(method = "explode", at = @At(value = "NEW",
        target = "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;Lnet/minecraft/world/phys/Vec3;FZLnet/minecraft/world/level/Explosion$BlockInteraction;)Lnet/minecraft/world/level/ServerExplosion;"))
    private ServerExplosion aiswap$attributeExplosion(ServerLevel level, Entity source, DamageSource damage,
        ExplosionDamageCalculator calculator, Vec3 center, float radius, boolean fire, Explosion.BlockInteraction blocks,
        Operation<ServerExplosion> original) {
        Entity host = MobDriver.hostFor(source);
        if (host == null) return original.call(level, source, damage, calculator, center, radius, fire, blocks);

        // Derive damage while the donor's original living-source classification is available.
        if (damage == null) damage = Explosion.getDefaultDamageSource(level, source);
        ServerExplosion explosion = original.call(level, host, damage, calculator, center, radius, fire, blocks);
        if (source instanceof Creeper) ((DriverExplosionAccess) (Object) explosion).aiswap$allowSelfDamage();
        return explosion;
    }
}
