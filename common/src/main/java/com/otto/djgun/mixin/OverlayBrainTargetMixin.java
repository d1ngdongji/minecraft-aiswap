package com.otto.djgun.mixin;

import com.otto.djgun.OverlayTargets;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Brain.class)
abstract class OverlayBrainTargetMixin {
    @Inject(method = "setMemoryInternal(Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;Ljava/lang/Object;)V",
        at = @At("HEAD"), cancellable = true)
    private void aiswap$keepSharedMemory(MemoryModuleType<?> type, Object value, CallbackInfo callback) {
        if (OverlayTargets.locks((Brain<?>) (Object) this, type)) callback.cancel();
    }

    @Inject(method = "setMemoryInternal(Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;Ljava/lang/Object;J)V",
        at = @At("HEAD"), cancellable = true)
    private void aiswap$keepExpiringSharedMemory(MemoryModuleType<?> type, Object value, long expiry, CallbackInfo callback) {
        if (OverlayTargets.locks((Brain<?>) (Object) this, type)) callback.cancel();
    }

    @Inject(method = "eraseMemory", at = @At("HEAD"), cancellable = true)
    private void aiswap$keepErasedSharedMemory(MemoryModuleType<?> type, CallbackInfo callback) {
        if (OverlayTargets.locks((Brain<?>) (Object) this, type)) callback.cancel();
    }
}
