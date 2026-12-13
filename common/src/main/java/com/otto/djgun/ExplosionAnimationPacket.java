package com.otto.djgun;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

record ExplosionAnimationPacket(int hostId) implements CustomPacketPayload {
    static final Type<ExplosionAnimationPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(AISwap.MODID, "creeper_detonation"));
    static final StreamCodec<RegistryFriendlyByteBuf, ExplosionAnimationPacket> CODEC =
        StreamCodec.composite(ByteBufCodecs.VAR_INT, ExplosionAnimationPacket::hostId, ExplosionAnimationPacket::new);

    @Override
    public Type<ExplosionAnimationPacket> type() {
        return TYPE;
    }

    void handle(Player viewer) {
        var host = viewer.level().getEntity(hostId);
        if (host != null) DriverExplosionAnimation.received(host);
    }
}
