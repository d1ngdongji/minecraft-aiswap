package com.otto.djgun;

import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

final class ExplosionAnimationData {
    private static final AttachmentType<Integer> LOCAL_START =
        AttachmentTypes.transientData("explosion_local_start", () -> 0);
    private static final AttachmentType<Float> FUSE =
        AttachmentTypes.synchronizedData("explosion_fuse", () -> 0.0F, ByteBufCodecs.FLOAT);

    private ExplosionAnimationData() {}

    static void registerNetworking() {
        PayloadTypeRegistry.clientboundPlay().register(ExplosionAnimationPacket.TYPE, ExplosionAnimationPacket.CODEC);
    }

    static void send(Entity host, ExplosionAnimationPacket packet) {
        for (ServerPlayer player : PlayerLookup.tracking(host)) {
            if (ServerPlayNetworking.canSend(player, ExplosionAnimationPacket.TYPE)) ServerPlayNetworking.send(player, packet);
        }
        if (host instanceof ServerPlayer player && ServerPlayNetworking.canSend(player, ExplosionAnimationPacket.TYPE)) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    static void start(Entity host, int tick) {
        host.setAttached(LOCAL_START, tick);
    }

    static @Nullable Integer startedAt(Entity host) {
        return host.getAttached(LOCAL_START);
    }

    static float fuse(Entity host) {
        Float progress = host.getAttached(FUSE);
        return progress == null ? 0.0F : progress;
    }

    static void setFuse(Entity host, float progress) {
        if (progress == fuse(host)) return;
        if (progress == 0.0F) host.removeAttached(FUSE);
        else host.setAttached(FUSE, progress);
    }
}
