package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.otto.djgun.DriverExplosionAnimation;
import com.otto.djgun.client.ExplosionFlash;
import com.otto.djgun.client.ExplosionRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class ExplosionEntityRenderMixin {
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void aiswap$sampleExplosion(Entity entity, float partialTicks, CallbackInfoReturnable<EntityRenderState> callback) {
        float fuse = DriverExplosionAnimation.fuse(entity);
        float pulse = DriverExplosionAnimation.pulse(entity, partialTicks);
        float swell = Math.max(Mth.square(Mth.square(fuse)), pulse);
        float fuseFlash = (int) (fuse * 10.0F) % 2 == 0 ? 0.0F : Math.max(fuse, 0.5F);
        ((ExplosionRenderState) callback.getReturnValue()).aiswap$setExplosionAnimation(swell, Math.max(fuseFlash, pulse));
    }

    @WrapOperation(method = "submit", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void aiswap$renderNonLivingExplosion(EntityRenderer<?, ?> renderer, EntityRenderState state, PoseStack poses,
        SubmitNodeCollector collector, CameraRenderState camera, Operation<Void> original) {
        boolean livingRenderer = renderer instanceof LivingEntityRenderer<?, ?, ?>;
        float swell = livingRenderer ? 0.0F : ExplosionRenderState.swell(state);
        float flash = livingRenderer ? 0.0F : ((ExplosionRenderState) state).aiswap$explosionFlash();
        EntityRenderState previous = ExplosionFlash.source();
        if (swell == 0.0F && flash == 0.0F && previous == null) {
            original.call(renderer, state, poses, collector, camera);
            return;
        }
        if (swell > 0.0F) {
            poses.pushPose();
            ExplosionRenderState.scale(poses, swell);
        }
        ExplosionFlash.setSource(flash > 0.0F ? state : null);
        try {
            original.call(renderer, state, poses, collector, camera);
        } finally {
            ExplosionFlash.setSource(previous);
            if (swell > 0.0F) poses.popPose();
        }
    }
}
