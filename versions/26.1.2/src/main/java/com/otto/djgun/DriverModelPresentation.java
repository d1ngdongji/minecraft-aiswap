package com.otto.djgun;

import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.renderer.entity.state.AllayRenderState;
import net.minecraft.client.renderer.entity.state.BatRenderState;
import net.minecraft.client.renderer.entity.state.CamelRenderState;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.entity.state.CreeperRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.EquineRenderState;
import net.minecraft.client.renderer.entity.state.FoxRenderState;
import net.minecraft.client.renderer.entity.state.GoatRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.client.renderer.entity.state.PandaRenderState;
import net.minecraft.client.renderer.entity.state.PolarBearRenderState;
import net.minecraft.client.renderer.entity.state.SheepRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.monster.illager.AbstractIllager.IllagerArmPose;
import net.minecraft.world.item.CrossbowItem;

import static com.otto.djgun.DriverPresentation.State.*;

/** Adjusts models that use client animation clocks instead of reading action flags directly. */
public final class DriverModelPresentation {
    private DriverModelPresentation() {}

    public static void apply(LivingEntity entity, EntityRenderState model, DriverPresentation.State state, float partialTicks) {
        long now = entity.level().getGameTime();
        float elapsed = Math.max(0, now - state.changedAt()) + partialTicks;
        float full = Mth.clamp(elapsed / 6.0F, 0.0F, 1.0F);
        boolean sitting = state.hasAction(SITTING);
        boolean sleeping = state.hasAction(SLEEPING);
        boolean charging = state.hasAction(CHARGING);
        boolean upright = state.hasAction(STANDING_UP);
        int tick = entity.tickCount;
        int startTick = tick - (int) Math.clamp(now - state.changedAt(), 0, 10_000);
        if (model instanceof HumanoidRenderState humanoid && humanoid.isVisuallySwimming) {
            humanoid.swimAmount = Math.max(humanoid.swimAmount, full);
        }
        switch (model) {
            case AllayRenderState allay -> {
                float phase = elapsed % 55.0F;
                allay.isDancing = state.hasAction(DANCING);
                allay.isSpinning = allay.isDancing && phase < 15.0F;
                allay.spinningProgress = allay.isDancing ? Mth.clamp(Math.min(phase, 30.0F - phase) / 15.0F, 0.0F, 1.0F) : 0.0F;
            }
            case FoxRenderState fox -> {
                if (fox.isCrouching) fox.crouchAmount = full * 3.0F;
            }
            case CatRenderState cat -> {
                cat.isSitting = sitting;
                cat.lieDownAmount = sleeping ? full : 0.0F;
                cat.lieDownAmountTail = cat.lieDownAmount;
                cat.relaxStateOneAmount = cat.lieDownAmount;
            }
            case PandaRenderState panda -> panda.sitAmount = sitting ? full : 0.0F;
            case PolarBearRenderState bear -> bear.standScale = upright || charging ? full * full : 0.0F;
            case GoatRenderState goat -> {
                if (charging) {
                    float maxHeadAngle = goat.isBaby ? 52.5F : Goat.MAX_ADDED_RAMMING_X_HEAD_ROT;
                    float lowerHead = Mth.clamp(elapsed / 20.0F, 0.0F, 1.0F);
                    goat.rammingXHeadRot = Mth.lerp(lowerHead, goat.xRot, maxHeadAngle) * Mth.DEG_TO_RAD;
                }
            }
            case SheepRenderState sheep -> {
                if (state.hasAction(EATING)) {
                    float lowerHead = Mth.clamp(elapsed / 4.0F, 0.0F, 1.0F);
                    float bite = 0.22F * Mth.sin(elapsed * 0.9F);
                    sheep.headEatPositionScale = lowerHead;
                    sheep.headEatAngleScale = Mth.lerp(lowerHead, sheep.xRot * Mth.DEG_TO_RAD, Mth.PI / 5.0F + bite);
                }
            }
            case EquineRenderState horse -> {
                horse.eatAnimation = state.hasAction(EATING) ? full : 0.0F;
                horse.feedingAnimation = horse.eatAnimation;
                horse.standAnimation = upright ? full : 0.0F;
            }
            case CreeperRenderState creeper -> creeper.swelling = state.swelling() >= 0.0F
                ? state.swelling() : charging ? Mth.clamp(elapsed / 30.0F, 0.0F, 1.0F) : 0.0F;
            case CamelRenderState camel -> {
                long sitTicks = Math.max(0, now - state.sitChangedAt());
                int sitStartTick = tick - (int) Math.min(sitTicks, 10_000);
                set(camel.sitAnimationState, sitting && sitTicks < 40, sitStartTick);
                set(camel.sitPoseAnimationState, sitting && sitTicks >= 40, sitStartTick + 40);
                set(camel.sitUpAnimationState, !sitting && state.sitChangedAt() != 0 && sitTicks < 52, sitStartTick);
                set(camel.dashAnimationState, !sitting && state.hasAction(DASHING), startTick);
            }
            case BatRenderState bat -> {
                set(bat.flyAnimationState, !sleeping, tick - Math.floorMod(tick, 60));
                set(bat.restAnimationState, sleeping, startTick);
            }
            case IllagerRenderState illager -> {
                if (!state.useItem().isEmpty()) {
                    switch (state.useItem().getUseAnimation()) {
                        case CROSSBOW -> {
                            illager.armPose = IllagerArmPose.CROSSBOW_CHARGE;
                            illager.maxCrossbowChargeDuration = CrossbowItem.getChargeDuration(state.useItem(), entity);
                        }
                        case BOW -> illager.armPose = IllagerArmPose.BOW_AND_ARROW;
                        default -> { }
                    }
                } else if (CrossbowItem.isCharged(state.mainProp())) {
                    illager.armPose = IllagerArmPose.CROSSBOW_HOLD;
                }
            }
            default -> { }
        }
        if (model instanceof HumanoidRenderState humanoid) {
            applyHumanoidArmPose(entity, humanoid, state);
        }
    }

    // Keep the enum switch and its compiler-generated class outside the renderer mixin.
    private static void applyHumanoidArmPose(LivingEntity entity, HumanoidRenderState model, DriverPresentation.State state) {
        if (state.useItem().isEmpty()) {
            if (CrossbowItem.isCharged(state.mainProp())) {
                setArmPose(model, entity.getMainArm(), ArmPose.CROSSBOW_HOLD);
            }
            return;
        }
        ArmPose pose = switch (state.useItem().getUseAnimation()) {
            case BLOCK -> ArmPose.BLOCK;
            case BOW -> ArmPose.BOW_AND_ARROW;
            case TRIDENT -> ArmPose.THROW_TRIDENT;
            case CROSSBOW -> ArmPose.CROSSBOW_CHARGE;
            case SPYGLASS -> ArmPose.SPYGLASS;
            case TOOT_HORN -> ArmPose.TOOT_HORN;
            case BRUSH -> ArmPose.BRUSH;
            case SPEAR -> ArmPose.SPEAR;
            default -> ArmPose.ITEM;
        };
        HumanoidArm arm = state.usedHand() == net.minecraft.world.InteractionHand.OFF_HAND ? entity.getMainArm().getOpposite() : entity.getMainArm();
        setArmPose(model, arm, pose);
    }

    private static void setArmPose(HumanoidRenderState model, HumanoidArm arm, ArmPose pose) {
        if (arm == HumanoidArm.RIGHT) model.rightArmPose = pose;
        else model.leftArmPose = pose;
    }

    private static void set(AnimationState animation, boolean active, int startTick) {
        if (active) animation.start(startTick);
        else animation.stop();
    }
}
