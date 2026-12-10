package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.otto.djgun.ChunkUpdateCleanup;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerChunkCache.class)
abstract class ChunkUpdateCleanupMixin {
    @WrapMethod(method = "runDistanceManagerUpdates")
    private boolean aiswap$finishDriverCleanupAfterChunkUpdates(Operation<Boolean> original) {
        ChunkUpdateCleanup.begin();
        boolean completed = false;
        try {
            boolean changed = original.call();
            completed = true;
            return changed;
        } finally {
            ChunkUpdateCleanup.end(completed);
        }
    }
}
