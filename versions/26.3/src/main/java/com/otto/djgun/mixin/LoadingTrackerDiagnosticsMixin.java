package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.otto.djgun.ChunkDiagnostics;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.server.level.LoadingChunkTracker")
abstract class LoadingTrackerDiagnosticsMixin {
    @Shadow @Final private DistanceManager distanceManager;

    @ModifyExpressionValue(method = "setLevel", at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z"))
    private boolean aiswap$afterEnqueue(boolean added, long chunk, int ticketLevel) {
        if (added) ChunkDiagnostics.queuedHolder(distanceManager, chunk, ticketLevel);
        return added;
    }
}
