package com.otto.djgun.mixin;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractArrow.class)
public interface ArrowFlightAccess {
    @Invoker("isInGround")
    boolean aiswap$isInGround();
}
