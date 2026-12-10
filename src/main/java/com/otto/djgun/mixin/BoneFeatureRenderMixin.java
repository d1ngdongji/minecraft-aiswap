package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.client.DriverBoneRenderer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Applies borrowed bone poses while the game prepares a model.
 *
 * <p>26.3 hooked {@code ModelFeatureRenderer.prepareModel}; 26.1.2 has no such method and instead
 * calls {@code Model.setupAnim} from {@code renderModel}. {@code setupAnim} is declared on
 * {@code Model} in this version, not on {@code EntityModel}.
 */
@Mixin(ModelFeatureRenderer.class)
abstract class BoneFeatureRenderMixin {
    @WrapOperation(method = "renderModel", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V"), require = 0)
    private void aiswap$applyBones(Model<?> model, Object state, Operation<Void> original) {
        original.call(model, state);
        DriverBoneRenderer.apply(model, state);
    }
}
