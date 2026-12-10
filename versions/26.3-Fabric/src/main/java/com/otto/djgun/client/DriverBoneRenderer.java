package com.otto.djgun.client;

import com.mojang.logging.LogUtils;
import com.otto.djgun.DriverBoneState;
import com.otto.djgun.DriverPresentation;
import com.otto.djgun.mixin.AgeableModels;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public final class DriverBoneRenderer {
    private static final ContextKey<BonePose> POSE = new ContextKey<>(Identifier.fromNamespaceAndPath("aiswap", "bone_pose"));
    private static final EntitySpawnRequest PREVIEW = new EntitySpawnRequest(EntitySpawnReason.LOAD, true);
    private static final ClassValue<List<Field>> TIMERS = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            var fields = new ArrayList<Field>();
            for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
                for (Field field : owner.getDeclaredFields()) {
                    if (field.getType() == AnimationState.class && !Modifier.isStatic(field.getModifiers())
                        && field.trySetAccessible()) fields.add(field);
                }
            }
            return List.copyOf(fields);
        }
    };

    private DriverBoneRenderer() {}

    public static boolean capture(Entity entity, EntityRenderer<?, ?> renderer, EntityRenderState renderState, float partial) {
        var cache = (BoneSourceAccess) entity;
        if (!(entity instanceof LivingEntity host) || !(renderer instanceof LivingEntityRenderer<?, ?, ?> target)
            || !entity.isAlive() || !entity.hasAttached(DriverBoneState.STATE)) {
            if (cache.aiswap$boneSource() != null) cache.aiswap$boneSource(null);
            return false;
        }

        var data = host.getAttached(DriverBoneState.STATE);
        var source = cache.aiswap$boneSource();
        if (source == null || source.generation != data.generation()) {
            source = new Source(data.generation(), data.changedAt() - DriverBoneState.CUE_LIFETIME);
            cache.aiswap$boneSource(source);
        }
        if (source.failed) return false;

        try {
            BonePose pose = source.sample(host, data, partial);
            if (pose == null || !pose.matches(model(target, host.isBaby()))) return false;
            ((RenderStateData) renderState).aiswap$set(POSE, pose);
            return true;
        } catch (RuntimeException ex) {
            source.failed = true;
            LogUtils.getLogger().debug("Unable to sample source model {}", data.source(), ex);
            return false;
        }
    }

    public static void apply(Model<?> model, Object renderState) {
        var pose = pose(renderState);
        if (pose != null) pose.apply(model);
    }

    public static void renderWithVisibility(Model<?> model, Object renderState, Runnable draw) {
        var pose = pose(renderState);
        if (pose == null) draw.run();
        else pose.renderWithVisibility(model, draw);
    }

    private static @Nullable BonePose pose(Object renderState) {
        return renderState instanceof LivingEntityRenderState living ? ((RenderStateData) living).aiswap$get(POSE) : null;
    }

    private static EntityModel<?> model(LivingEntityRenderer<?, ?, ?> renderer, boolean baby) {
        if (renderer instanceof AgeableModels ageable) return baby ? ageable.aiswap$babyModel() : ageable.aiswap$adultModel();
        return renderer.getModel();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void animate(EntityModel model, LivingEntityRenderState state) {
        model.setupAnim(state);
    }

    private record SavedPart(ModelPart part, PartPose pose, boolean visible, boolean skipDraw) {
        private SavedPart(ModelPart part) {
            this(part, new PartPose(part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.xScale, part.yScale, part.zScale), part.visible, part.skipDraw);
        }

        private void restore() {
            part.loadPose(pose);
            part.visible = visible;
            part.skipDraw = skipDraw;
        }
    }

    public static final class Source {
        private final int generation;
        private final long epoch;
        private final Map<AnimationState, Long> cueTimers = new IdentityHashMap<>();
        private final JukeboxSignal jukebox = new JukeboxSignal();
        private @Nullable Mob animated;
        private @Nullable Mob neutral;
        private @Nullable Mob cueReceiver;
        private @Nullable DriverBoneState previous;
        private int lastCue;
        private boolean failed;

        private Source(int generation, long epoch) {
            this.generation = generation;
            this.epoch = epoch;
        }

        private @Nullable BonePose sample(LivingEntity host, DriverBoneState data, float partial) {
            if (animated == null || neutral == null) {
                if (!(data.source().create(host.level(), PREVIEW) instanceof Mob source)
                    || !(data.source().create(host.level(), PREVIEW) instanceof Mob baseline)) return null;
                animated = source;
                neutral = baseline;
            }

            var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(animated);
            if (!(renderer instanceof LivingEntityRenderer<?, ?, ?> livingRenderer)) return null;
            long now = host.level().getGameTime();
            copyFrame(animated, host, now);
            copyFrame(neutral, host, now);
            sync(animated, data, DriverPresentation.state(host));
            cueTimers.entrySet().removeIf(entry -> {
                if (now - entry.getValue() < DriverBoneState.CUE_LIFETIME) return false;
                if (entry.getKey().getTimeInMillis(clock(now)) == (now - entry.getValue()) * 50) entry.getKey().stop();
                return true;
            });
            for (var cue : data.cues()) {
                if (cue.sequence() <= lastCue) continue;
                lastCue = cue.sequence();
                if (now - cue.at() < DriverBoneState.CUE_LIFETIME) playCue(host, data, cue);
            }

            if (host.level() instanceof ClientLevel level) jukebox.update(animated, level);
            var sourceState = (LivingEntityRenderState) renderer.createRenderState(animated, partial);
            var neutralState = (LivingEntityRenderState) renderer.createRenderState(neutral, partial);
            // Evaluate both at the same time and locomotion phase, so idle and ordinary walking cancel.
            sourceState.walkAnimationPos = neutralState.walkAnimationPos = host.walkAnimation.position(partial);
            sourceState.walkAnimationSpeed = neutralState.walkAnimationSpeed = host.walkAnimation.speed(partial);
            sourceState.isBaby = neutralState.isBaby = animated.isBaby();
            var sourceModel = model(livingRenderer, animated.isBaby());
            var savedPose = sourceModel.allParts().stream().map(SavedPart::new).toList();
            try {
                animate(sourceModel, neutralState);
                var baseline = BonePose.capture(sourceModel);
                animate(sourceModel, sourceState);
                return BonePose.between(sourceModel, baseline);
            } finally {
                savedPose.forEach(SavedPart::restore);
            }
        }

        private void sync(Mob source, DriverBoneState data, DriverPresentation.@Nullable State presentation) {
            if (presentation != null) {
                equip(source, InteractionHand.MAIN_HAND, presentation.mainProp());
                equip(source, InteractionHand.OFF_HAND, presentation.offProp());
            }
            if (previous == data) return;

            var updates = new ArrayList<SynchedEntityData.DataValue<?>>();
            for (int i = 0; i < data.data().size(); i++) {
                var item = data.data().get(i);
                if (previous == null || !DriverBoneState.sameValue(item.value(), previous.data().get(i).value())) updates.add(item);
            }
            if (!updates.isEmpty()) {
                int now = source.tickCount;
                source.tickCount = clock(data.changedAt());
                source.getEntityData().assignValues(updates);
                source.tickCount = now;
            }
            previous = data;
        }

        private static void equip(Mob source, InteractionHand hand, ItemStack item) {
            if (!ItemStack.matches(source.getItemInHand(hand), item)) source.setItemInHand(hand, item.copy());
        }

        private void copyFrame(Mob entity, LivingEntity host, long time) {
            entity.tickCount = clock(time);
            entity.snapTo(host.position(), host.getYRot(), host.getXRot());
            entity.yBodyRotO = entity.yBodyRot = host.yBodyRot;
            entity.yHeadRotO = entity.yHeadRot = host.yHeadRot;
            entity.setOnGround(host.onGround());
        }

        private int clock(long time) {
            return (int) (time - epoch);
        }

        private void playCue(LivingEntity host, DriverBoneState data, DriverBoneState.Cue cue) {
            if (animated == null) return;
            var timers = TIMERS.get(animated.getClass());
            if (timers.isEmpty()) return;
            if (cueReceiver == null) {
                if (!(data.source().create(host.level(), PREVIEW) instanceof Mob receiver)) return;
                cueReceiver = receiver;
                cueReceiver.setSilent(true);
            }

            // Read the native animation clocks without ticking the preview or copying event side effects.
            try {
                for (Field timer : timers) ((AnimationState) timer.get(cueReceiver)).stop();
                copyFrame(cueReceiver, host, cue.at());
                cueReceiver.handleEntityEvent(cue.event());
                for (Field timer : timers) {
                    var recorded = (AnimationState) timer.get(cueReceiver);
                    if (recorded.isStarted()) {
                        var playing = (AnimationState) timer.get(animated);
                        playing.copyFrom(recorded);
                        cueTimers.put(playing, cue.at());
                    }
                }
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException("Cannot read source animation clocks", ex);
            }
        }
    }
}
