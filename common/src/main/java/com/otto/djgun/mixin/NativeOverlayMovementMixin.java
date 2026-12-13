package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.otto.djgun.NativeOverlayTick;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
abstract class NativeOverlayMovementMixin {
    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
    private Vec3 aiswap$combineAiMotion(Vec3 requested, @Local(argsOnly = true) MoverType type) {
        if (type != MoverType.SELF) return requested;
        return NativeOverlayTick.movement((Entity) (Object) this, requested);
    }
}
