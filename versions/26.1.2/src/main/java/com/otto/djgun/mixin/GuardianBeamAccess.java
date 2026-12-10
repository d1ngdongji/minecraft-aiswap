package com.otto.djgun.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.GuardianRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GuardianRenderer.class)
public interface GuardianBeamAccess {
    @Invoker("renderBeam")
    static void aiswap$drawBeam(PoseStack poses, SubmitNodeCollector collector, Vec3 direction,
                                float time, float charge, float textureOffset) {
        throw new AssertionError();
    }
}
