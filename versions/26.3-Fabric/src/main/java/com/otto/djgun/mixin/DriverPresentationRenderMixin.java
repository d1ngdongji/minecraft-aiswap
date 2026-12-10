package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.DriverModelPresentation;
import com.otto.djgun.DriverPresentation;
import com.otto.djgun.client.DriverBoneRenderer;
import com.otto.djgun.client.RenderStateData;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderer.class)
abstract class DriverPresentationRenderMixin {
    @WrapOperation(
        method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V")
    )
    private void aiswap$extractPresentation(EntityRenderer<?, ?> renderer, Entity entity, EntityRenderState renderState,
                                              float partialTicks, Operation<Void> original) {
        ((RenderStateData) renderState).aiswap$clear();
        if (DriverBoneRenderer.capture(entity, renderer, renderState, partialTicks)) {
            original.call(renderer, entity, renderState, partialTicks);
            return;
        }
        DriverPresentation.render(entity, () -> {
            original.call(renderer, entity, renderState, partialTicks);
            var presentation = DriverPresentation.renderingState(entity);
            if (presentation == null || !(entity instanceof LivingEntity living)) return;
            DriverModelPresentation.apply(living, renderState, presentation, partialTicks);
        });
    }
}
