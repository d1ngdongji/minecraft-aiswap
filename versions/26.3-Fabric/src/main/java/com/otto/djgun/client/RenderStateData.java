package com.otto.djgun.client;

import net.minecraft.util.context.ContextKey;
import org.jspecify.annotations.Nullable;

public interface RenderStateData {
    <T> void aiswap$set(ContextKey<T> key, @Nullable T value);
    <T> @Nullable T aiswap$get(ContextKey<T> key);
    void aiswap$clear();
}
