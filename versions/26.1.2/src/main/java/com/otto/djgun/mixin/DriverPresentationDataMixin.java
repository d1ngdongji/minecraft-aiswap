package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.otto.djgun.DriverPresentation;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SynchedEntityData.class)
abstract class DriverPresentationDataMixin {
    @ModifyReturnValue(method = "get", at = @At("RETURN"))
    private <T> T aiswap$readPresentation(T original, EntityDataAccessor<T> accessor) {
        return DriverPresentation.renderValue((SynchedEntityData) (Object) this, accessor, original);
    }
}
