package com.otto.djgun.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

public final class ExplosionCustomVertices extends ExplosionOverlayVertices {
    public ExplosionCustomVertices(VertexConsumer delegate, int overlay) {
        super(delegate, overlay);
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
        delegate.setUv3(u, v);
        return this;
    }
}
