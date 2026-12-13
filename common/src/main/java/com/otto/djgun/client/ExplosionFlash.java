package com.otto.djgun.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.jspecify.annotations.Nullable;

/** Carries the flash through an entity's submissions, including models with their own render state. */
public final class ExplosionFlash {
    private static final ThreadLocal<EntityRenderState> SOURCE = new ThreadLocal<>();

    private ExplosionFlash() {}

    public static @Nullable EntityRenderState source() {
        return SOURCE.get();
    }

    public static void setSource(@Nullable EntityRenderState state) {
        if (state == null) SOURCE.remove();
        else SOURCE.set(state);
    }

    public static int overlay(int original) {
        EntityRenderState state = source();
        if (state == null) return original;
        float flash = ((ExplosionRenderState) state).aiswap$explosionFlash();
        return OverlayTexture.pack(Math.max(OverlayTexture.u(flash), original & 0xFFFF), OverlayTexture.v(false));
    }
}
