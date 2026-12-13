package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.otto.djgun.client.ExplosionRenderState;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class ExplosionLivingRenderMixin {
    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;scale(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void aiswap$scaleLivingHost(LivingEntityRenderer<?, ?, ?> renderer, LivingEntityRenderState state,
        PoseStack poses, Operation<Void> original) {
        original.call(renderer, state, poses);
        float swell = ExplosionRenderState.swell(state);
        if (swell > 0.0F) ExplosionRenderState.scale(poses, swell);
    }

    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getOverlayCoords(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)I"))
    private int aiswap$flashLivingHost(LivingEntityRenderState state, float whiteOverlay, Operation<Integer> original) {
        float flash = ((ExplosionRenderState) state).aiswap$explosionFlash();
        if (flash <= 0.0F) return original.call(state, whiteOverlay);
        // Display the white flash over the simultaneous red damage overlay.
        return OverlayTexture.pack(Math.max(flash, whiteOverlay), false);
    }
}
