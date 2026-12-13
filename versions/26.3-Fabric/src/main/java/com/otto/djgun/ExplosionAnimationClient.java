package com.otto.djgun;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class ExplosionAnimationClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(ExplosionAnimationPacket.TYPE,
            (payload, context) -> payload.handle(context.player()));
    }
}
