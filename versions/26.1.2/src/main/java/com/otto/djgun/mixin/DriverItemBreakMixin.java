package com.otto.djgun.mixin;

import com.otto.djgun.DriverWorldEvents;
import com.otto.djgun.MobDriver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows the donor's broken equipment on the visible host. */
@Mixin(LivingEntity.class)
public abstract class DriverItemBreakMixin {
    // 26.3 passes the broken ItemStack; 26.1.2 passes the Item.
    @Inject(method = "onEquippedItemBroken", at = @At("HEAD"))
    private void aiswap$showDonorEquipmentBreak(Item brokenItem, EquipmentSlot slot, CallbackInfo ci) {
        LivingEntity donor = (LivingEntity) (Object) this;
        Entity host = MobDriver.hostFor(donor);
        if (host != null && donor.level() instanceof ServerLevel level) {
            DriverWorldEvents.brokenItem(level, donor, host, new ItemStack(brokenItem));
        }
    }
}
