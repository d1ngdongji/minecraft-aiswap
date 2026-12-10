package com.otto.djgun;

import com.mojang.serialization.Codec;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

final class AttachmentTypes {
    private AttachmentTypes() {}

    static <T> AttachmentType<T> persistent(String path, Codec<T> codec) {
        return AttachmentRegistry.createPersistent(id(path), codec);
    }

    static <T> AttachmentType<T> transientData(String path, Supplier<T> initializer) {
        return AttachmentRegistry.create(id(path), builder -> builder.initializer(initializer));
    }

    static <T> AttachmentType<T> synchronizedData(String path, Supplier<T> initializer,
                                                   StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        return AttachmentRegistry.create(id(path), builder -> builder.initializer(initializer)
            .syncWith(codec, AttachmentSyncPredicate.all()));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AISwap.MODID, path);
    }
}
