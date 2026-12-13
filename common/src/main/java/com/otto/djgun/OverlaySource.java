package com.otto.djgun;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;

record OverlaySource(Identifier id, boolean movement, boolean facing, Optional<UUID> returnTo) {
    static final Codec<OverlaySource> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Identifier.CODEC.fieldOf("id").forGetter(OverlaySource::id),
        Codec.BOOL.optionalFieldOf("movement", true).forGetter(OverlaySource::movement),
        Codec.BOOL.optionalFieldOf("facing", true).forGetter(OverlaySource::facing),
        UUIDUtil.CODEC.optionalFieldOf("return_to").forGetter(OverlaySource::returnTo)
    ).apply(instance, OverlaySource::new));
}
