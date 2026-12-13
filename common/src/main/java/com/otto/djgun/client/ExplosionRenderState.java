package com.otto.djgun.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

public interface ExplosionRenderState {
    void aiswap$setExplosionAnimation(float swell, float flash);

    float aiswap$explosionSwell();

    float aiswap$explosionFlash();

    static float swell(EntityRenderState state) {
        return ((ExplosionRenderState) state).aiswap$explosionSwell();
    }

    static void scale(PoseStack poses, float swell) {
        float width = 1.0F + 0.4F * swell;
        poses.scale(width, 1.0F + 0.1F * swell, width);
    }
}
