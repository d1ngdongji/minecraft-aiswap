package com.otto.djgun;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;

@Mod(AISwap.MODID)
public class AISwap {
    public static final String MODID = "aiswap";

    public AISwap(IEventBus modBus) {
        AISwapRules.register(modBus);
        SelectorTool.register(modBus);
        modBus.addListener(ExplosionAnimationData::registerNetworking);
        ChunkDiagnostics.registerReport();
        NeoForge.EVENT_BUS.addListener(ChunkDiagnostics::starting);
        NeoForge.EVENT_BUS.addListener(ChunkDiagnostics::tick);
        NeoForge.EVENT_BUS.addListener(ChunkDiagnostics::stopped);
        NeoForge.EVENT_BUS.addListener(TestMenu::registerCommands);
        NeoForge.EVENT_BUS.addListener(AISwapRules::onRuleChanged);
        NeoForge.EVENT_BUS.addListener(MobDriver::entityJoining);
        NeoForge.EVENT_BUS.addListener(MobDriver::entityLeaving);
        NeoForge.EVENT_BUS.addListener(RandomAI::entityJoining);
        NeoForge.EVENT_BUS.addListener(RandomAI::beforeServerTick);
        NeoForge.EVENT_BUS.addListener(RandomAI::serverStopped);
    }
}
