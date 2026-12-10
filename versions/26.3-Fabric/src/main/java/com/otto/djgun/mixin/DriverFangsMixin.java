package com.otto.djgun.mixin;

import com.otto.djgun.MobDriver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EvokerFangs.class)
public abstract class DriverFangsMixin {
    @Unique private EntityReference<Entity> aiswap$nonLivingOwner;

    @ModifyVariable(method = "setOwner", at = @At("HEAD"), argsOnly = true)
    private LivingEntity aiswap$transferOwner(LivingEntity owner) {
        Entity host = MobDriver.hostFor(owner);
        aiswap$nonLivingOwner = host != null && !(host instanceof LivingEntity) ? EntityReference.of(host) : null;
        return host == null ? owner : host instanceof LivingEntity living ? living : null;
    }

    @Inject(method = "dealDamageTo", at = @At("HEAD"), cancellable = true)
    private void aiswap$damageForObjectOwner(LivingEntity target, CallbackInfo ci) {
        if (aiswap$nonLivingOwner == null) return;
        EvokerFangs fangs = (EvokerFangs) (Object) this;
        Entity owner = aiswap$nonLivingOwner.getEntity(fangs.level(), Entity.class);
        if (owner == null || !(fangs.level() instanceof ServerLevel level)) return;
        ci.cancel();
        if (!target.isAlive() || target.isInvulnerable() || owner.isAlliedTo(target)) return;
        DamageSource source = fangs.damageSources().source(DamageTypes.INDIRECT_MAGIC, fangs, owner);
        if (target.hurtServer(level, source, 6.0F)) EnchantmentHelper.doPostAttackEffects(level, target, source);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("RETURN"))
    private void aiswap$readObjectOwner(ValueInput input, CallbackInfo ci) {
        aiswap$nonLivingOwner = EntityReference.read(input, "AISwapObjectOwner");
    }

    @Inject(method = "addAdditionalSaveData", at = @At("RETURN"))
    private void aiswap$writeObjectOwner(ValueOutput output, CallbackInfo ci) {
        EntityReference.store(aiswap$nonLivingOwner, output, "AISwapObjectOwner");
    }
}
