package com.otto.djgun.mixin;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Internal chunk diagnostics depend on vanilla method bodies and local variables. */
public final class AISwapMixinPlugin implements IMixinConfigPlugin {
    private static final Set<String> CHUNK_INTERNALS = Set.of(
        "com.otto.djgun.mixin.ChunkCacheDiagnosticsMixin",
        "com.otto.djgun.mixin.DistanceDiagnosticsMixin",
        "com.otto.djgun.mixin.LoadingTrackerDiagnosticsMixin");

    private boolean chunkDiagnostics;

    @Override
    public void onLoad(String mixinPackage) {
        boolean enabled = Boolean.parseBoolean(System.getProperty("aiswap.chunkDiagnostics", "true"));
        var loader = FabricLoader.getInstance();
        boolean optimizedChunks = loader.isModLoaded("lithium") || loader.isModLoaded("c2me")
            || loader.isModLoaded("c2me-base");
        chunkDiagnostics = enabled && !optimizedChunks;
        if (enabled && optimizedChunks) {
            LoggerFactory.getLogger("aiswap").info(
                "Lithium/C2ME detected: skipping vanilla chunk-internal diagnostics; deferred AI cleanup remains enabled.");
        }
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return !CHUNK_INTERNALS.contains(mixinClassName) || chunkDiagnostics;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
