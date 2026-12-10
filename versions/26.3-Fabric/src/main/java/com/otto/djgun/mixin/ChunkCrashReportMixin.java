package com.otto.djgun.mixin;

import com.otto.djgun.ChunkDiagnostics;
import net.minecraft.SystemReport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SystemReport.class)
abstract class ChunkCrashReportMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void aiswap$includeChunkDiagnostics(CallbackInfo ci) {
        if (ChunkDiagnostics.active()) {
            ((SystemReport) (Object) this).setDetail("AISwap chunk diagnostics", ChunkDiagnostics::report);
        }
    }
}
