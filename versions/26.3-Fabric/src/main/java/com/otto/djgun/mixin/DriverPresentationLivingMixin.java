package com.otto.djgun.mixin;

import com.otto.djgun.DriverPresentation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class DriverPresentationLivingMixin {
    @Inject(method = "getItemBySlot", at = @At("HEAD"), cancellable = true)
    private void aiswap$showProp(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> callback) {
        var state = DriverPresentation.renderingState((LivingEntity) (Object) this);
        if (state != null && !state.prop(slot).isEmpty()) callback.setReturnValue(state.prop(slot));
    }

    @Inject(method = "isUsingItem", at = @At("HEAD"), cancellable = true)
    private void aiswap$isUsingItem(CallbackInfoReturnable<Boolean> callback) {
        var state = DriverPresentation.renderingState((LivingEntity) (Object) this);
        if (state != null) callback.setReturnValue(!state.useItem().isEmpty());
    }

    @Inject(method = "getUsedItemHand", at = @At("HEAD"), cancellable = true)
    private void aiswap$getUsedItemHand(CallbackInfoReturnable<InteractionHand> callback) {
        var state = DriverPresentation.renderingState((LivingEntity) (Object) this);
        if (state != null) callback.setReturnValue(state.usedHand());
    }

    @Inject(method = "getUseItem", at = @At("HEAD"), cancellable = true)
    private void aiswap$getUseItem(CallbackInfoReturnable<ItemStack> callback) {
        var state = DriverPresentation.renderingState((LivingEntity) (Object) this);
        if (state != null) callback.setReturnValue(state.useItem());
    }

    @Inject(method = "getTicksUsingItem()I", at = @At("HEAD"), cancellable = true)
    private void aiswap$getTicksUsingItem(CallbackInfoReturnable<Integer> callback) {
        LivingEntity entity = (LivingEntity) (Object) this;
        var state = DriverPresentation.renderingState(entity);
        if (state != null) callback.setReturnValue(state.useItem().isEmpty() ? 0 : state.useTicks(entity));
    }

    @Inject(method = "getUseItemRemainingTicks", at = @At("HEAD"), cancellable = true)
    private void aiswap$getUseItemRemainingTicks(CallbackInfoReturnable<Integer> callback) {
        LivingEntity entity = (LivingEntity) (Object) this;
        var state = DriverPresentation.renderingState(entity);
        if (state != null) {
            callback.setReturnValue(state.useItem().isEmpty() ? 0
                : Math.max(0, state.useItem().getUseDuration(entity) - state.useTicks(entity)));
        }
    }
}
