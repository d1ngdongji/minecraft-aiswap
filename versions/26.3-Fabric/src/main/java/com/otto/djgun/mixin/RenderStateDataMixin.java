package com.otto.djgun.mixin;

import com.otto.djgun.client.RenderStateData;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.context.ContextKey;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
abstract class RenderStateDataMixin implements RenderStateData {
    @Unique private final Map<ContextKey<?>, Object> aiswap$renderData = new HashMap<>();

    @Override
    public <T> void aiswap$set(ContextKey<T> key, @Nullable T value) {
        if (value == null) aiswap$renderData.remove(key);
        else aiswap$renderData.put(key, value);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> @Nullable T aiswap$get(ContextKey<T> key) {
        return (T) aiswap$renderData.get(key);
    }

    @Override
    public void aiswap$clear() {
        aiswap$renderData.clear();
    }
}
