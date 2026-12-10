package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.otto.djgun.ChunkDiagnostics;
import java.util.Set;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DistanceManager.class)
abstract class DistanceDiagnosticsMixin {
    @Shadow @Final protected Set<ChunkHolder> chunksToUpdateFutures;

    @WrapMethod(method = "runAllUpdates")
    private boolean aiswap$traceUpdate(ChunkMap map, Operation<Boolean> original) {
        if (!ChunkDiagnostics.active()) return original.call(map);

        var manager = (DistanceManager) (Object) this;
        ChunkDiagnostics.enterUpdate(manager, chunksToUpdateFutures.size());
        try {
            return original.call(map);
        } catch (RuntimeException | Error error) {
            ChunkDiagnostics.updateFailed(chunksToUpdateFutures.size(), error);
            throw error;
        } finally {
            ChunkDiagnostics.exitUpdate();
        }
    }

    @Inject(method = "runAllUpdates", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ChunkHolder;updateHighestAllowedStatus(Lnet/minecraft/server/level/ChunkMap;)V"))
    private void aiswap$beforeStatus(ChunkMap map, CallbackInfoReturnable<Boolean> callback,
                                    @Local(ordinal = 0) ChunkHolder holder) {
        ChunkDiagnostics.holder(holder, false, chunksToUpdateFutures.size());
    }

    @Inject(method = "runAllUpdates", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ChunkHolder;updateFutures(Lnet/minecraft/server/level/ChunkMap;Ljava/util/concurrent/Executor;)V"))
    private void aiswap$beforeFutures(ChunkMap map, CallbackInfoReturnable<Boolean> callback,
                                     @Local(ordinal = 0) ChunkHolder holder) {
        ChunkDiagnostics.holder(holder, true, chunksToUpdateFutures.size());
    }

    @Inject(method = "runAllUpdates", at = {
        @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/server/level/ChunkHolder;updateHighestAllowedStatus(Lnet/minecraft/server/level/ChunkMap;)V"),
        @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/server/level/ChunkHolder;updateFutures(Lnet/minecraft/server/level/ChunkMap;Ljava/util/concurrent/Executor;)V")
    }, require = 2)
    private void aiswap$afterHolder(ChunkMap map, CallbackInfoReturnable<Boolean> callback) {
        ChunkDiagnostics.holderReturned();
    }

    @Inject(method = "runAllUpdates", at = @At(value = "INVOKE", target = "Ljava/util/Set;clear()V"))
    private void aiswap$beforeClear(ChunkMap map, CallbackInfoReturnable<Boolean> callback) {
        ChunkDiagnostics.clearingQueue((DistanceManager) (Object) this, chunksToUpdateFutures.size());
    }
}
