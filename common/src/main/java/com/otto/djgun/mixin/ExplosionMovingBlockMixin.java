package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.otto.djgun.client.ExplosionRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import net.minecraft.client.renderer.entity.state.FallingBlockRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FallingBlockRenderer.class)
abstract class ExplosionMovingBlockMixin {
    @Unique private static final BlockDisplayContext AISWAP_FLASH_CONTEXT = BlockDisplayContext.create();

    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/FallingBlockRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitMovingBlock(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/block/MovingBlockRenderState;I)V"),
        require = 0)
    private void aiswap$flashMovingBlock(SubmitNodeCollector collector, PoseStack poses, MovingBlockRenderState movingBlock,
        int outline, Operation<Void> original, @Local(argsOnly = true) FallingBlockRenderState source) {
        if (!aiswap$submitFlash(collector, poses, movingBlock, source, outline)) {
            original.call(collector, poses, movingBlock, outline);
        }
    }

    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/FallingBlockRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitMovingBlock(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/block/MovingBlockRenderState;)V"),
        require = 0)
    private void aiswap$flashMovingBlockLegacy(SubmitNodeCollector collector, PoseStack poses, MovingBlockRenderState movingBlock,
        Operation<Void> original, @Local(argsOnly = true) FallingBlockRenderState source) {
        if (!aiswap$submitFlash(collector, poses, movingBlock, source, 0)) {
            original.call(collector, poses, movingBlock);
        }
    }

    @Unique
    private static boolean aiswap$submitFlash(SubmitNodeCollector collector, PoseStack poses, MovingBlockRenderState movingBlock,
        FallingBlockRenderState source, int outline) {
        float flash = ((ExplosionRenderState) source).aiswap$explosionFlash();
        if (flash <= 0.0F) return false;

        // Moving blocks use terrain shaders. Submit the flashing frame with the block display shaders.
        var state = movingBlock.blockState;
        var model = new BlockModelRenderState();
        Minecraft.getInstance().getModelManager().getBlockModelSet().get(state)
            .update(model, state, AISWAP_FLASH_CONTEXT, state.getSeed(movingBlock.randomSeedPos));
        if (model.isEmpty()) return false;

        model.submit(poses, collector, source.lightCoords, OverlayTexture.pack(flash, false), outline);
        return true;
    }
}
