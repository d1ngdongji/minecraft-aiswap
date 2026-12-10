package com.otto.djgun;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.attachment.AttachmentType;
import org.jspecify.annotations.Nullable;

public final class DriverNameTag {
    static final AttachmentType<EntityType<?>> SOURCE = AttachmentType.<EntityType<?>>builder(() -> EntityTypes.PIG)
        .sync(ByteBufCodecs.idMapper(BuiltInRegistries.ENTITY_TYPE)).build();

    private DriverNameTag() {}

    static void sync(Entity host, boolean enabled) {
        EntityType<?> source = enabled && EntityHosts.selectable(host) && !(host instanceof Mob mob && mob.isNoAi())
            ? EntityHosts.current(host) : null;
        var previous = host.getExistingDataOrNull(SOURCE);
        if (source == previous) return;
        if (source == null) host.removeData(SOURCE);
        else host.setData(SOURCE, source);
    }

    public static @Nullable Component label(Entity host) {
        var source = host.getExistingDataOrNull(SOURCE);
        return source == null ? null : Component.translatable("label.aiswap.driver_name", source.getDescription());
    }
}
