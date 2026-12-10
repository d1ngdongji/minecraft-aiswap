package com.otto.djgun.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientLevel.class)
public interface ClientLevelEvents {
    @Accessor("levelEventHandler")
    LevelEventHandler aiswap$levelEventHandler();
}
