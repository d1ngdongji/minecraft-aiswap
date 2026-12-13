package com.otto.djgun.mixin;

import com.otto.djgun.client.ExplosionRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
abstract class ExplosionRenderStateMixin implements ExplosionRenderState {
    @Unique private float aiswap$explosionSwell;
    @Unique private float aiswap$explosionFlash;

    @Override
    public void aiswap$setExplosionAnimation(float swell, float flash) {
        aiswap$explosionSwell = swell;
        aiswap$explosionFlash = flash;
    }

    @Override
    public float aiswap$explosionSwell() {
        return aiswap$explosionSwell;
    }

    @Override
    public float aiswap$explosionFlash() {
        return aiswap$explosionFlash;
    }
}
