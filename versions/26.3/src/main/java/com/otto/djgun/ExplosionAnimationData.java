package com.otto.djgun;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jspecify.annotations.Nullable;

final class ExplosionAnimationData {
    static final AttachmentType<Integer> LOCAL_START = AttachmentType.builder(() -> 0).build();
    static final AttachmentType<Float> FUSE = AttachmentType.builder(() -> 0.0F).sync(ByteBufCodecs.FLOAT).build();

    private ExplosionAnimationData() {}

    static void registerNetworking(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(ExplosionAnimationPacket.TYPE, ExplosionAnimationPacket.CODEC,
            (payload, context) -> payload.handle(context.player()));
    }

    static void send(Entity host, ExplosionAnimationPacket packet) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(host, packet);
    }

    static void start(Entity host, int tick) {
        host.setData(LOCAL_START, tick);
    }

    static @Nullable Integer startedAt(Entity host) {
        return host.getExistingDataOrNull(LOCAL_START);
    }

    static float fuse(Entity host) {
        Float progress = host.getExistingDataOrNull(FUSE);
        return progress == null ? 0.0F : progress;
    }

    static void setFuse(Entity host, float progress) {
        if (progress == fuse(host)) return;
        if (progress == 0.0F) host.removeData(FUSE);
        else host.setData(FUSE, progress);
    }
}
