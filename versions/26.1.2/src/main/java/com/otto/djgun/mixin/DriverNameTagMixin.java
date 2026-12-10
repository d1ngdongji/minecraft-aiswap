package com.otto.djgun.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.otto.djgun.DriverNameTag;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class DriverNameTagMixin {
    @Unique private static final ContextKey<Component> AISWAP_AI_NAME =
        new ContextKey<>(Identifier.fromNamespaceAndPath("aiswap", "driver_name"));
    @Unique private static final ContextKey<Vec3> AISWAP_AI_ANCHOR =
        new ContextKey<>(Identifier.fromNamespaceAndPath("aiswap", "driver_name_anchor"));

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void aiswap$extractAiName(Entity host, float partial, CallbackInfoReturnable<EntityRenderState> callback) {
        var label = DriverNameTag.label(host);
        if (label == null || !host.isAlive() || host.isInvisible()) return;
        var state = callback.getReturnValue();
        if (state.distanceToCameraSq >= 64 * 64) return;
        Vec3 anchor = host.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, host.getYRot(partial));
        if (anchor == null) anchor = new Vec3(0, host.getBbHeight(), 0);
        // Leave one line above the vanilla name and one above the score, if present.
        if (state.nameTag != null) anchor = anchor.add(0, 0.3, 0);
        if (state.scoreText != null) anchor = anchor.add(0, 0.3, 0);
        state.setRenderData(AISWAP_AI_NAME, label);
        state.setRenderData(AISWAP_AI_ANCHOR, anchor);
    }

    @Inject(method = "submit", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void aiswap$submitAiName(EntityRenderState state, CameraRenderState camera, double x, double y, double z,
                                     PoseStack poses, SubmitNodeCollector collector, CallbackInfo callback) {
        var label = state.getRenderData(AISWAP_AI_NAME);
        if (label == null) return;
        collector.submitNameTag(poses, state.getRenderData(AISWAP_AI_ANCHOR), 0, label, false, state.lightCoords, state.distanceToCameraSq, camera);
    }
}
