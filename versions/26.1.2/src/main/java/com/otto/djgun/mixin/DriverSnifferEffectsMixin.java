package com.otto.djgun.mixin;

import com.otto.djgun.MobDriver;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Sniffer.class)
public abstract class DriverSnifferEffectsMixin {
    @Shadow private BlockPos getHeadBlock() { throw new AssertionError(); }

    @Inject(method = "emitDiggingParticles", at = @At("HEAD"))
    private void aiswap$showDrivenDigging(AnimationState animation, CallbackInfoReturnable<Sniffer> cir) {
        Sniffer donor = (Sniffer) (Object) this;
        Entity host = MobDriver.hostFor(donor);
        if (host == null || donor.tickCount % 10 != 0 || !(donor.level() instanceof ServerLevel level)) return;
        long time = animation.getTimeInMillis(donor.tickCount);
        if (time <= 1700L || time >= 6000L) return;

        BlockPos head = getHeadBlock();
        BlockPos ground = head.below();
        BlockState state = level.getBlockState(ground);
        if (state.getRenderShape() == RenderShape.INVISIBLE) return;
        Vec3 position = Vec3.atCenterOf(head).add(0.0, -0.65, 0.0);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), position.x, position.y, position.z,
            18, 0.22, 0.12, 0.22, 0.08);
        if (!donor.isSilent() && !host.isSilent()) {
            level.playSound(null, position.x, position.y, position.z,
                state.getSoundType(level, ground, donor).getHitSound(), donor.getSoundSource(), 0.5F, 0.5F);
        }
    }
}
