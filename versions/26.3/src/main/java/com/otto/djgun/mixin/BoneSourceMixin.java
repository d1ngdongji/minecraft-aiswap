package com.otto.djgun.mixin;

import com.otto.djgun.client.BoneSourceAccess;
import com.otto.djgun.client.DriverBoneRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Entity.class)
abstract class BoneSourceMixin implements BoneSourceAccess {
    @Unique private DriverBoneRenderer.Source aiswap$boneSource;

    @Override
    public DriverBoneRenderer.Source aiswap$boneSource() {
        return aiswap$boneSource;
    }

    @Override
    public void aiswap$boneSource(DriverBoneRenderer.Source source) {
        aiswap$boneSource = source;
    }
}
