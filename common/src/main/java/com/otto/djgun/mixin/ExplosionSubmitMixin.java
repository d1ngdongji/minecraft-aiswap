package com.otto.djgun.mixin;

import com.otto.djgun.client.ExplosionCustomVertices;
import com.otto.djgun.client.ExplosionFlash;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SubmitNodeCollection.class)
abstract class ExplosionSubmitMixin {
    @ModifyVariable(method = {"submitModel*", "submitBlockModel*", "submitItem*"}, at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int aiswap$flashModel(int overlay) {
        return ExplosionFlash.overlay(overlay);
    }

    @ModifyVariable(method = "submitMultiLayerBlockModel", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private int aiswap$flashMultiLayerBlock(int overlay) {
        return ExplosionFlash.overlay(overlay);
    }

    @ModifyVariable(method = "submitCustomGeometry", at = @At("HEAD"), argsOnly = true)
    private SubmitNodeCollector.CustomGeometryRenderer aiswap$flashCustomGeometry(SubmitNodeCollector.CustomGeometryRenderer renderer) {
        int overlay = ExplosionFlash.overlay(OverlayTexture.NO_OVERLAY);
        if (overlay == OverlayTexture.NO_OVERLAY) return renderer;
        // Custom geometry is drawn after submission, so capture the overlay with its draw callback.
        return (pose, buffer) -> renderer.render(pose, new ExplosionCustomVertices(buffer, overlay));
    }
}
