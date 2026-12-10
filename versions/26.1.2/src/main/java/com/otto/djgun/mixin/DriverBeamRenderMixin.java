package com.otto.djgun.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.otto.djgun.DriverBeam;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.GuardianRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class DriverBeamRenderMixin {
    @Unique private static final ContextKey<Vec3> AISWAP_DIRECTION = new ContextKey<>(Identifier.fromNamespaceAndPath("aiswap", "beam_direction"));
    @Unique private static final ContextKey<Float> AISWAP_TIME = new ContextKey<>(Identifier.fromNamespaceAndPath("aiswap", "beam_time"));
    @Unique private static final ContextKey<Float> AISWAP_CHARGE = new ContextKey<>(Identifier.fromNamespaceAndPath("aiswap", "beam_charge"));

    // 26.1.2's shouldRender takes (Entity, Frustum, double, double, double) with no partial tick.
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private void aiswap$includeBeam(Entity host, Frustum frustum, double x, double y, double z,
                                    CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValue() || !host.hasData(DriverBeam.STATE) || !host.shouldRender(x, y, z)) return;
        Entity target = host.level().getEntity(host.getData(DriverBeam.STATE).targetId());
        if (target != null && frustum.isVisible(new AABB(host.getEyePosition(),
            target.position().add(0, target.getBbHeight() * 0.5, 0)))) callback.setReturnValue(true);
    }

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void aiswap$captureBeam(Entity host, float partial, CallbackInfoReturnable<EntityRenderState> callback) {
        if (!host.isAlive() || !host.hasData(DriverBeam.STATE)) return;
        var beam = host.getData(DriverBeam.STATE);
        Entity target = host.level().getEntity(beam.targetId());
        if (target == null) return;
        Vec3 end = target.getPosition(partial).add(0, target.getBbHeight() * 0.5, 0);
        float time = Math.clamp(host.level().getGameTime() - beam.startedAt() + partial, 0, beam.duration());
        var state = callback.getReturnValue();
        if (state instanceof GuardianRenderState guardian) {
            guardian.attackTargetPosition = end;
            guardian.eyePosition = host.getEyePosition(partial);
            guardian.attackTime = time;
            guardian.attackScale = time / beam.duration();
        } else {
            state.setRenderData(AISWAP_DIRECTION, end.subtract(host.getEyePosition(partial)));
            state.setRenderData(AISWAP_TIME, time);
            state.setRenderData(AISWAP_CHARGE, time / beam.duration());
        }
    }

    @Inject(method = "submit", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void aiswap$submitBeam(EntityRenderState state, CameraRenderState camera, double x, double y, double z,
                                   PoseStack poses, SubmitNodeCollector collector, CallbackInfo callback) {
        Vec3 direction = state.getRenderData(AISWAP_DIRECTION);
        if (direction == null) return;
        float time = state.getRenderData(AISWAP_TIME);
        poses.pushPose();
        poses.translate(0, state.eyeHeight, 0);
        GuardianBeamAccess.aiswap$drawBeam(poses, collector, direction, time, state.getRenderData(AISWAP_CHARGE), time * 0.5F % 1.0F);
        poses.popPose();
    }
}
