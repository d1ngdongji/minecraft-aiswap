package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.otto.djgun.ChunkDiagnostics;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
abstract class ChunkCacheDiagnosticsMixin {
    @Shadow @Final public ServerLevel level;
    @Shadow @Final private DistanceManager distanceManager;

    @Inject(method = "getChunkFutureMainThread", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerChunkCache;runDistanceManagerUpdates()Z"))
    private void aiswap$beforeImmediateLoad(int x, int z, ChunkStatus status, boolean loadOrGenerate,
        CallbackInfoReturnable<CompletableFuture<ChunkResult<ChunkAccess>>> callback) {
        ChunkDiagnostics.requested(level, distanceManager, x, z, status, loadOrGenerate, false);
    }

    @Inject(method = "getChunk", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerChunkCache$MainThreadExecutor;managedBlock(Ljava/util/function/BooleanSupplier;)V"))
    private void aiswap$beforeChunkWait(int x, int z, ChunkStatus status, boolean loadOrGenerate,
        CallbackInfoReturnable<ChunkAccess> callback, @Local(ordinal = 0) CompletableFuture<?> future) {
        if (!future.isDone()) ChunkDiagnostics.requested(level, distanceManager, x, z, status, loadOrGenerate, true);
    }
}
