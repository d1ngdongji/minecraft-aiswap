package com.otto.djgun.mixin;

import com.otto.djgun.AISwapRules;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.otto.djgun.BehaviorDriver;
import com.otto.djgun.HostMovement;
import com.otto.djgun.EntityHosts;
import com.otto.djgun.OverlayTargets;
import com.otto.djgun.HostEvents;
import com.otto.djgun.MobDriver;
import com.otto.djgun.RandomAggro;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import com.otto.djgun.TestSubject;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MobAiMixin implements TestSubject, RandomAggro.SaveAccess {
    @Shadow @Final protected GoalSelector goalSelector;
    @Shadow @Final protected GoalSelector targetSelector;
    @Shadow private void burnUndead() { throw new AssertionError(); }
    @Shadow protected abstract InteractionResult mobInteract(Player player, InteractionHand hand);

    @Unique private EntityType<?> aiswap$profile;
    @Unique private BehaviorDriver aiswap$driver;
    @Unique private RandomAggro aiswap$randomAggro;

    @Override
    public EntityType<?> aiswap$current() {
        return aiswap$profile;
    }

    @Override
    public void aiswap$apply(EntityType<?> profile) {
        if (aiswap$profile == profile) return;
        Mob mob = (Mob) (Object) this;
        if (aiswap$profile != null) HostEvents.releaseInteractions(mob);
        aiswap$releaseDriver();
        aiswap$profile = null;
        aiswap$resetBodyAi();
        aiswap$profile = profile;
        if (profile == null) HostMovement.restorePrediction(mob);
    }

    @Override
    public void aiswap$resetBodyAi() {
        Mob mob = (Mob) (Object) this;
        if (aiswap$randomAggro != null) aiswap$randomAggro.clear(mob);
        aiswap$stop(goalSelector);
        aiswap$stop(targetSelector);
        mob.getNavigation().stop();
        mob.setTarget(null);
        mob.setAggressive(false);
        if (mob instanceof Creeper creeper) creeper.setSwellDir(-1);
    }

    @Override
    public InteractionResult aiswap$interact(Player player, InteractionHand hand) {
        return mobInteract(player, hand);
    }

    @Override
    public BehaviorDriver aiswap$driver() {
        Mob mob = (Mob) (Object) this;
        if (aiswap$profile == null || !(mob.level() instanceof ServerLevel level) || mob.isNoAi() || !mob.isAlive()) return null;
        if (aiswap$driver == null) aiswap$driver = BehaviorDriver.create(mob, aiswap$profile, level);
        return aiswap$driver;
    }

    @Override
    public boolean aiswap$tickDriver() {
        Mob mob = (Mob) (Object) this;
        boolean overlay = EntityHosts.hasOverlays(mob);
        if (aiswap$profile == null && !overlay) return false;
        if (!(mob.level() instanceof ServerLevel level)) return false;
        if (mob.isNoAi() || !mob.isAlive()) {
            aiswap$releaseDriver();
            if (overlay) EntityHosts.release(mob);
            MobDriver.clearAnimation(mob);
            HostMovement.restorePrediction(mob);
            return false;
        }
        if (overlay) {
            if (EntityHosts.keepsNativeAi(mob) || !EntityHosts.tickMobOverlay(mob)) return false;
            if (mob.is(EntityTypeTags.BURN_IN_DAYLIGHT)) burnUndead();
            return true;
        }
        try {
            BehaviorDriver driver = aiswap$driver();
            boolean playerControlled = mob.getControllingPassenger() instanceof Player;
            if (!playerControlled || driver instanceof MobDriver) driver.tick();
            if (playerControlled) {
                HostMovement.restorePrediction(mob);
                return false;
            }
            if (mob.is(EntityTypeTags.BURN_IN_DAYLIGHT)) burnUndead();
            HostMovement.syncDriverMovement(mob);
            return true;
        } catch (RuntimeException ex) {
            String pair = EntityType.getKey(mob.getType()) + " ← " + EntityType.getKey(aiswap$profile);
            LogUtils.getLogger().warn("Restoring native AI for {} ({})", mob.getUUID(), pair, ex);
            aiswap$apply(null);
            if (AISwapRules.showAiInterruptMessages(level.getGameRules())) {
                for (var player : level.players()) {
                    if (player.distanceToSqr(mob) <= 24 * 24) {
                        player.sendSystemMessage(Component.translatable("message.aiswap.ai_interrupted", pair));
                    }
                }
            }
            return false;
        }
    }

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void aiswap$keepAuthoritativeTarget(LivingEntity target, CallbackInfo callback) {
        if (OverlayTargets.follows((Mob) (Object) this)) callback.cancel();
    }

    @Inject(method = "setTarget", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;target:Lnet/minecraft/world/entity/LivingEntity;", shift = At.Shift.AFTER))
    private void aiswap$receiveTarget(LivingEntity target, CallbackInfo callback) {
        Mob mob = (Mob) (Object) this;
        if (!EntityHosts.keepsNativeAi(mob)) HostEvents.targetChanged(mob, mob.getTargetUnchecked());
    }

    @Inject(method = "serverAiStep", at = @At("HEAD"))
    private void aiswap$applyRandomAggro(CallbackInfo callback) {
        Mob mob = (Mob) (Object) this;
        Entity host = MobDriver.hostFor(mob);
        if (host != null || aiswap$profile == null && (!EntityHosts.hasOverlays(mob) || EntityHosts.keepsNativeAi(mob))) {
            aiswap$randomAggro = RandomAggro.tick(mob, host == null ? mob : host, aiswap$randomAggro);
        }
    }

    @Override
    public boolean aiswap$hasTemporaryAnger() {
        return aiswap$randomAggro != null && aiswap$randomAggro.ownsNeutralAnger((Mob) (Object) this);
    }

    @Override
    public void aiswap$releaseDriver() {
        BehaviorDriver driver = aiswap$driver;
        aiswap$driver = null;
        if (driver != null) {
            try {
                driver.close();
            } catch (RuntimeException ex) {
                LogUtils.getLogger().warn("Error stopping AI source", ex);
            }
        }
    }

    @Inject(method = "burnUndead", at = @At("HEAD"), cancellable = true)
    private void aiswap$useHostDaylightBurn(CallbackInfo callback) {
        if (MobDriver.hostFor((Mob) (Object) this) != null) callback.cancel();
    }

    @WrapWithCondition(method = "baseTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;playAmbientSound()V"))
    private boolean aiswap$playAmbientSound(Mob mob) {
        return !MobDriver.mutesAmbientSounds(mob);
    }

    @Unique
    private static void aiswap$stop(GoalSelector selector) {
        for (WrappedGoal goal : selector.getAvailableGoals()) {
            if (goal.isRunning()) goal.stop();
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void aiswap$save(ValueOutput output, CallbackInfo callback) {
        if (aiswap$profile != null) output.putString("aiswap:profile", EntityType.getKey(aiswap$profile).toString());
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void aiswap$load(ValueInput input, CallbackInfo callback) {
        Identifier id = input.getString("aiswap:profile").map(Identifier::tryParse).orElse(null);
        EntityType<?> type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        Mob mob = (Mob) (Object) this;
        aiswap$apply(type == mob.getType() ? null : type);
    }
}
