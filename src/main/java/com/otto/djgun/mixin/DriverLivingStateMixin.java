package com.otto.djgun.mixin;

import com.otto.djgun.HostEvents;
import com.otto.djgun.MobDriver;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class DriverLivingStateMixin {
    @Shadow @Final private Map<Holder<MobEffect>, MobEffectInstance> activeEffects;
    @Shadow protected abstract void actuallyHurt(ServerLevel level, DamageSource source, float damage);

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void aiswap$reactWithoutDamage(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> callback) {
        if (MobDriver.isRelayingHit((LivingEntity) (Object) this, source)) {
            actuallyHurt(level, source, damage);
            callback.setReturnValue(true);
        }
    }

    @Inject(method = "actuallyHurt", at = @At("HEAD"), cancellable = true)
    private void aiswap$skipCopiedDamage(ServerLevel level, DamageSource source, float damage, CallbackInfo callback) {
        if (MobDriver.isRelayingHit((LivingEntity) (Object) this, source)) callback.cancel();
    }

    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void aiswap$copyAcceptedHit(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> callback) {
        LivingEntity body = (LivingEntity) (Object) this;
        if (callback.getReturnValueZ() && !MobDriver.isRelayingHit(body, source)) HostEvents.hurt(body, source, damage);
    }

    // 26.3 exposes getLastDamageSource(int timeout); 26.1.2 only has the no-argument form.
    @Inject(method = "getLastDamageSource()Lnet/minecraft/world/damagesource/DamageSource;", at = @At("HEAD"), cancellable = true)
    private void aiswap$readHostDamageSource(CallbackInfoReturnable<DamageSource> callback) {
        LivingEntity donor = (LivingEntity) (Object) this;
        Entity body = MobDriver.hostFor(donor);
        if (body != null) {
            DamageSource damage = body instanceof LivingEntity host ? host.getLastDamageSource() : null;
            callback.setReturnValue(damage != null ? damage : MobDriver.lastHostHit(donor, 100));
        }
    }

    @Inject(method = "getLastHurtByPlayer", at = @At("HEAD"), cancellable = true)
    private void aiswap$readHostAttackingPlayer(CallbackInfoReturnable<Player> callback) {
        if (MobDriver.hostFor((LivingEntity) (Object) this) instanceof LivingEntity host) {
            callback.setReturnValue(host.getLastHurtByPlayer());
        }
    }

    @Inject(method = "getAttributeValue", at = @At("HEAD"), cancellable = true)
    private void aiswap$readHostAttribute(Holder<Attribute> attribute, CallbackInfoReturnable<Double> callback) {
        LivingEntity donor = (LivingEntity) (Object) this;
        Entity host = MobDriver.hostFor(donor);
        if (host == null) return;

        boolean attack = attribute.equals(Attributes.ATTACK_DAMAGE);
        if (host instanceof LivingEntity living && living.getAttributes().hasAttribute(attribute)) {
            double value = living.getAttributeValue(attribute);
            callback.setReturnValue(attack ? Math.max(value, MobDriver.minimumAttackDamage(donor)) : value);
        } else if (attack) {
            callback.setReturnValue(MobDriver.minimumAttackDamage(donor));
        }
    }

    @Inject(method = "getAttributeBaseValue", at = @At("HEAD"), cancellable = true)
    private void aiswap$readHostBaseAttribute(Holder<Attribute> attribute, CallbackInfoReturnable<Double> callback) {
        if (MobDriver.hostFor((LivingEntity) (Object) this) instanceof LivingEntity host
            && host.getAttributes().hasAttribute(attribute)) {
            callback.setReturnValue(host.getAttributeBaseValue(attribute));
        }
    }

    @Inject(method = "hasEffect", at = @At("HEAD"), cancellable = true)
    private void aiswap$hasHostEffect(Holder<MobEffect> effect, CallbackInfoReturnable<Boolean> callback) {
        if (MobDriver.hostFor((LivingEntity) (Object) this) instanceof LivingEntity host && host.hasEffect(effect)) {
            callback.setReturnValue(true);
        }
    }

    @Inject(method = "getEffect", at = @At("HEAD"), cancellable = true)
    private void aiswap$readHostEffect(Holder<MobEffect> effect, CallbackInfoReturnable<MobEffectInstance> callback) {
        if (MobDriver.hostFor((LivingEntity) (Object) this) instanceof LivingEntity host) {
            MobEffectInstance instance = host.getEffect(effect);
            if (instance != null) callback.setReturnValue(new MobEffectInstance(instance));
        }
    }

    @Inject(method = "getActiveEffects", at = @At("HEAD"), cancellable = true)
    private void aiswap$readHostEffects(CallbackInfoReturnable<Collection<MobEffectInstance>> callback) {
        if (MobDriver.hostFor((LivingEntity) (Object) this) instanceof LivingEntity host && !host.getActiveEffects().isEmpty()) {
            callback.setReturnValue(aiswap$mergeHostEffects(host).values());
        }
    }

    @Inject(method = "getActiveEffectsMap", at = @At("HEAD"), cancellable = true)
    private void aiswap$readHostEffectMap(CallbackInfoReturnable<Map<Holder<MobEffect>, MobEffectInstance>> callback) {
        if (MobDriver.hostFor((LivingEntity) (Object) this) instanceof LivingEntity host && !host.getActiveEffects().isEmpty()) {
            callback.setReturnValue(aiswap$mergeHostEffects(host));
        }
    }

    @Unique
    private Map<Holder<MobEffect>, MobEffectInstance> aiswap$mergeHostEffects(LivingEntity host) {
        // Let AI observe host effects without ticking or mutating them on the source.
        Map<Holder<MobEffect>, MobEffectInstance> effects = new HashMap<>(activeEffects);
        for (MobEffectInstance effect : host.getActiveEffects()) {
            effects.put(effect.getEffect(), new MobEffectInstance(effect));
        }
        return effects;
    }
}
