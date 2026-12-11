package com.otto.djgun.mixin;

import com.otto.djgun.DriverWorldEvents;
import com.otto.djgun.MobDriver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class DriverItemBreakMixin {
    @Inject(method = "onEquippedItemBroken", at = @At("HEAD"))
    private void aiswap$showDonorEquipmentBreak(ItemStack brokenItem, EquipmentSlot slot, CallbackInfo ci) {
        LivingEntity donor = (LivingEntity) (Object) this;
        Entity host = MobDriver.hostFor(donor);
        if (host != null && donor.level() instanceof ServerLevel level) {
            DriverWorldEvents.brokenItem(level, donor, host, brokenItem);
        }
    }
}
