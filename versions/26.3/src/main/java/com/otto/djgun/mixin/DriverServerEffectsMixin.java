package com.otto.djgun.mixin;

import com.otto.djgun.DriverWorldEvents;
import com.otto.djgun.MobDriver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.gameevent.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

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

    @ModifyArgs(method = "explode", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/ServerExplosion;<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;Lnet/minecraft/world/phys/Vec3;FZLnet/minecraft/world/level/Explosion$BlockInteraction;)V"))
    private void aiswap$attributeExplosion(Args args) {
        Entity source = args.get(1);
        Entity host = MobDriver.hostFor(source);
        if (host == null) return;
        DamageSource damage = args.get(2);
        // Derive damage while the donor's original living-source classification is available.
        if (damage == null) damage = Explosion.getDefaultDamageSource((ServerLevel) (Object) this, source);
        args.set(1, host);
        args.set(2, damage);
    }
}
