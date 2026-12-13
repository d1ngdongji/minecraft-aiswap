package com.otto.djgun;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

record OverlayNative(boolean enabled, boolean movement, boolean facing) {
    static final OverlayNative DEFAULT = new OverlayNative(false, true, true);

    OverlayNative withSettings(Boolean enabled, Boolean movement, Boolean facing) {
        return new OverlayNative(enabled == null ? this.enabled : enabled,
            movement == null ? this.movement : movement, facing == null ? this.facing : facing);
    }
    static final Codec<OverlayNative> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.BOOL.optionalFieldOf("enabled", false).forGetter(OverlayNative::enabled),
        Codec.BOOL.optionalFieldOf("movement", true).forGetter(OverlayNative::movement),
        Codec.BOOL.optionalFieldOf("facing", true).forGetter(OverlayNative::facing)
    ).apply(instance, OverlayNative::new));
}
