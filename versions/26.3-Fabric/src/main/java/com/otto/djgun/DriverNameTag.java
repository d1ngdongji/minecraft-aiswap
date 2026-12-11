package com.otto.djgun;

import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import org.jspecify.annotations.Nullable;

public final class DriverNameTag {
    static final AttachmentType<EntityType<?>> SOURCE = AttachmentTypes.synchronizedData("driver_name",
        () -> EntityTypes.PIG, ByteBufCodecs.idMapper(BuiltInRegistries.ENTITY_TYPE));

    private DriverNameTag() {}

    static void sync(Entity host, boolean enabled) {
        EntityType<?> source = enabled && EntityHosts.selectable(host) && !(host instanceof Mob mob && mob.isNoAi())
            ? EntityHosts.current(host) : null;
        var previous = host.hasAttached(SOURCE) ? host.getAttached(SOURCE) : null;
        if (source == previous) return;
        if (source == null) host.removeAttached(SOURCE);
        else host.setAttached(SOURCE, source);
    }

    public static @Nullable Component label(Entity host) {
        var source = host.hasAttached(SOURCE) ? host.getAttached(SOURCE) : null;
        return source == null ? null : Component.translatable("label.aiswap.driver_name", source.getDescription());
    }
}
