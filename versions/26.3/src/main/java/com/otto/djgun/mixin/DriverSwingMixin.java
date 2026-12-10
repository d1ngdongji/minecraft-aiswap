package com.otto.djgun.mixin;

import com.otto.djgun.DriverCombat;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class DriverSwingMixin implements DriverCombat.AnimationAccess {
    @Shadow @Final private LivingEntity.SwingState swingState;

    @Unique private DriverCombat aiswap$combat;

    @Override
    public DriverCombat aiswap$combat() {
        if (aiswap$combat == null) aiswap$combat = new DriverCombat();
        return aiswap$combat;
    }

    @Inject(method = "swing", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerLevel;getChunkSource()Lnet/minecraft/server/level/ServerChunkCache;"))
    private void aiswap$captureSwing(InteractionHand hand, SwingAnimation animation, boolean sendToSwingingEntity,
            CallbackInfoReturnable<Boolean> callback) {
        LivingEntity self = (LivingEntity) (Object) this;
        DriverCombat.swung(self, self.getCurrentSwing());
    }

    @Override
    public void aiswap$animateSwing(InteractionHand hand, SwingAnimation animation, int duration) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level() instanceof ServerLevel level && swingState.startIfAble(hand, animation, duration)) {
            // The host supplies the animation, while item callbacks and damage stay on the driver.
            level.getChunkSource().sendToTrackingPlayersAndSelf(self, new ClientboundSwingAnimationPacket(self, hand, animation));
        }
    }
}
