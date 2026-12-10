package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.otto.djgun.client.DriverBoneRenderer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Applies borrowed bone poses while animating and drawing a submitted model. */
@Mixin(ModelFeatureRenderer.class)
abstract class BoneFeatureRenderMixin {
    @WrapOperation(method = "renderModel", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V"), require = 1)
    private void aiswap$applyBones(Model<?> model, Object state, Operation<Void> original) {
        original.call(model, state);
        DriverBoneRenderer.apply(model, state);
    }

    @WrapOperation(method = "renderModel", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
        require = 1)
    private void aiswap$drawVisibleBones(Model<?> model, PoseStack poses, VertexConsumer buffer, int light, int overlay, int color,
                                        Operation<Void> original, SubmitNodeStorage.ModelSubmit<?> submit) {
        DriverBoneRenderer.renderWithVisibility(model, submit.state(), () -> original.call(model, poses, buffer, light, overlay, color));
    }
}
