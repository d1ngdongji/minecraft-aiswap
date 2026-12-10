package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.client.DriverBoneRenderer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Re-applies borrowed bone poses for render layers, which reset the model after the main pass. */
@Mixin(LivingEntityRenderer.class)
abstract class BoneLayerRenderMixin {
    // setupAnim is declared on Model in 26.1.2, not on EntityModel.
    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V"), require = 0)
    private void aiswap$applyLayerBones(Model<?> model, Object state, Operation<Void> original) {
        original.call(model, state);
        DriverBoneRenderer.apply(model, state);
    }
}
