package com.otto.djgun.mixin;

import net.minecraft.world.entity.animal.bee.Bee;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Bee.class)
public interface BeeWaterAccess {
    @Accessor("underWaterTicks")
    int aiswap$getUnderWaterTicks();

    @Accessor("underWaterTicks")
    void aiswap$setUnderWaterTicks(int ticks);
}
