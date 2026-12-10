package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.otto.djgun.HostMovement;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntity.class)
abstract class ItemEntityMovementMixin extends Entity {
    @Unique private boolean aiswap$suppressPrediction;
    @Unique private @Nullable InterpolationHandler aiswap$serverInterpolation;

    private ItemEntityMovementMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public @Nullable InterpolationHandler getInterpolation() {
        if (aiswap$serverInterpolation == null && aiswap$isServerDriven()) {
            aiswap$serverInterpolation = new InterpolationHandler(this, 1);
        }
        return aiswap$serverInterpolation != null ? aiswap$serverInterpolation : super.getInterpolation();
    }

    @WrapMethod(method = "tick")
    private void aiswap$tickMovement(Operation<Void> original) {
        if (!aiswap$isServerDriven()) {
            // Consume any last position packet before returning control to vanilla physics.
            if (aiswap$serverInterpolation != null) {
                aiswap$serverInterpolation.interpolate();
                aiswap$serverInterpolation = null;
            }
            original.call();
            return;
        }

        // Keep the normal item tick, including its animation age and previous render position.
        aiswap$suppressPrediction = true;
        try {
            original.call();
        } finally {
            aiswap$suppressPrediction = false;
        }
        if (!isRemoved() && aiswap$serverInterpolation != null) {
            aiswap$serverInterpolation.interpolate();
        }
    }

    @Override
    public void move(MoverType moverType, Vec3 movement) {
        if (!aiswap$suppressPrediction) super.move(moverType, movement);
    }

    @Override
    public void setDeltaMovement(Vec3 movement) {
        if (!aiswap$suppressPrediction) super.setDeltaMovement(movement);
    }

    @Override
    public void snapTo(double x, double y, double z, float yRot, float xRot) {
        if (aiswap$serverInterpolation != null) aiswap$serverInterpolation.cancel();
        super.snapTo(x, y, z, yRot, xRot);
    }

    @Unique
    private boolean aiswap$isServerDriven() {
        return level().isClientSide() && HostMovement.isServerDriven(this);
    }
}
