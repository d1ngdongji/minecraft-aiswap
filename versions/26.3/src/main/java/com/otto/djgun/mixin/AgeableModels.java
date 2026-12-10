package com.otto.djgun.mixin;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AgeableMobRenderer.class)
public interface AgeableModels {
    @Accessor("adultModel")
    EntityModel<?> aiswap$adultModel();

    @Accessor("babyModel")
    EntityModel<?> aiswap$babyModel();
}
