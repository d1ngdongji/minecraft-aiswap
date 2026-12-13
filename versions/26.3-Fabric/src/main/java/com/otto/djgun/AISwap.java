package com.otto.djgun;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AISwap implements ModInitializer {
    public static final String MODID = "aiswap";
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

    @Override
    public void onInitialize() {
        SelectorTool.register();
        TestMenu.registerCommands();
        AISwapRules.register();
        // Register the synchronized attachments before any players begin tracking entities.
        DriverNameTag.SOURCE.identifier();
        ExplosionAnimationData.registerNetworking();
        ServerLifecycleEvents.SERVER_STARTING.register(ChunkDiagnostics::starting);
        ServerTickEvents.START_SERVER_TICK.register(ChunkDiagnostics::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(ChunkDiagnostics::stopped);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            MobDriver.entityJoining(entity, false);
            RandomAI.entityJoining(entity);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> MobDriver.entityLeaving(entity));
        ServerTickEvents.START_SERVER_TICK.register(RandomAI::beforeServerTick);
        ServerLifecycleEvents.SERVER_STOPPED.register(RandomAI::serverStopped);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
