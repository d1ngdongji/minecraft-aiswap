package com.otto.djgun.client;

import com.otto.djgun.mixin.ModelPartChildren;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Applies source pose deltas in the local coordinates of matched model parts. */
public final class BonePose {
    private static final Map<Model<?>, Rig> RIGS = new WeakHashMap<>();
    private final Map<String, Motion> motions;

    private BonePose(Map<String, Motion> motions) {
        this.motions = motions;
    }

    static Map<String, Transform> capture(Model<?> model) {
        var transforms = new LinkedHashMap<String, Transform>();
        rig(model).paths.forEach((path, bone) -> transforms.put(path, Transform.read(bone.part)));
        return transforms;
    }

    static BonePose between(Model<?> source, Map<String, Transform> neutral) {
        var motions = new LinkedHashMap<String, Motion>();
        Rig rig = rig(source);
        rig.paths.forEach((path, bone) -> {
            Transform from = neutral.get(path);
            Transform to = Transform.read(bone.part);
            if (from.isFinite() && to.isFinite() && (from.visible != to.visible || from.movesTo(to))) {
                motions.put(path, new Motion(bone, rig.names.get(bone.name) == bone.part, from, to));
            }
        });
        return new BonePose(motions);
    }

    boolean matches(Model<?> model) {
        Rig target = rig(model);
        return motions.values().stream().anyMatch(motion -> motion.from.movesTo(motion.to) && target.match(motion) != null)
            || hasVisibleReplacement(target);
    }

    void apply(Model<?> model) {
        Rig target = rig(model);
        for (var motion : motions.values()) {
            ModelPart part = target.match(motion);
            if (part != null && motion.from.movesTo(motion.to)) motion.apply(part);
        }
    }

    void renderWithVisibility(Model<?> model, Runnable draw) {
        Rig target = rig(model);
        if (!hasVisibleReplacement(target)) {
            draw.run();
            return;
        }
        var previous = new IdentityHashMap<ModelPart, Boolean>();
        try {
            for (var motion : motions.values()) {
                if (motion.from.visible == motion.to.visible) continue;
                ModelPart part = target.match(motion);
                if (part != null && part.visible != motion.to.visible) {
                    previous.putIfAbsent(part, part.visible);
                    part.visible = motion.to.visible;
                }
            }
            draw.run();
        } finally {
            previous.forEach((part, visible) -> part.visible = visible);
        }
    }

    // Keep the host mesh visible when a pose swaps in parts its model lacks.
    private boolean hasVisibleReplacement(Rig target) {
        boolean exposesParts = false;
        for (var motion : motions.values()) {
            if (motion.from.visible || !motion.to.visible) continue;
            if (target.match(motion) == null) return false;
            exposesParts = true;
        }
        return exposesParts;
    }

    private static Rig rig(Model<?> model) {
        return RIGS.computeIfAbsent(model, key -> {
            var paths = new LinkedHashMap<String, Bone>();
            collect(key.root(), "", paths);
            var names = new HashMap<String, ModelPart>();
            for (Bone bone : paths.values()) {
                if (names.containsKey(bone.name)) names.put(bone.name, null);
                else names.put(bone.name, bone.part);
            }
            return new Rig(paths, names);
        });
    }

    private static void collect(ModelPart root, String parent, Map<String, Bone> paths) {
        ((ModelPartChildren) (Object) root).aiswap$children().forEach((name, part) -> {
            String path = parent + "/" + name;
            paths.put(path, new Bone(path, normalized(name), part));
            collect(part, path, paths);
        });
    }

    private static String normalized(String name) {
        return name.toLowerCase(java.util.Locale.ROOT).replace("_", "").replace("-", "")
            .replace("foreleg", "frontleg").replace("hindleg", "backleg").replace("rearleg", "backleg")
            .replace("torso", "body");
    }

    private record Rig(Map<String, Bone> paths, Map<String, ModelPart> names) {
        ModelPart match(Motion motion) {
            Bone samePath = paths.get(motion.source.path);
            if (samePath != null) return samePath.part;
            return motion.uniqueName ? names.get(motion.source.name) : null;
        }
    }

    private record Bone(String path, String name, ModelPart part) {}

    private static float boneLength(ModelPart part) {
        var rest = part.getInitialPose();
        return Mth.sqrt(rest.x() * rest.x() + rest.y() * rest.y() + rest.z() * rest.z());
    }

    record Transform(float x, float y, float z, float xRot, float yRot, float zRot, float sx, float sy, float sz, boolean visible) {
        static Transform read(ModelPart part) {
            return new Transform(part.x, part.y, part.z, part.xRot, part.yRot, part.zRot,
                part.xScale, part.yScale, part.zScale, part.visible);
        }

        boolean movesTo(Transform next) {
            return difference(x, next.x) || difference(y, next.y) || difference(z, next.z)
                || difference(xRot, next.xRot) || difference(yRot, next.yRot) || difference(zRot, next.zRot)
                || difference(sx, next.sx) || difference(sy, next.sy) || difference(sz, next.sz);
        }

        private static boolean difference(float a, float b) {
            return Math.abs(a - b) > 0.0001F;
        }

        boolean isFinite() {
            return Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)
                && Float.isFinite(xRot) && Float.isFinite(yRot) && Float.isFinite(zRot)
                && Float.isFinite(sx) && Float.isFinite(sy) && Float.isFinite(sz);
        }

        Quaternionf rotation() {
            return new Quaternionf().rotationZYX(zRot, yRot, xRot);
        }
    }

    private record Motion(Bone source, boolean uniqueName, Transform from, Transform to) {
        void apply(ModelPart target) {
            float fromLength = boneLength(source.part);
            float toLength = boneLength(target);
            float ratio = fromLength > 0.1F && toLength > 0.1F ? Mth.clamp(toLength / fromLength, 0.25F, 4.0F) : 1.0F;
            target.x += (to.x - from.x) * ratio;
            target.y += (to.y - from.y) * ratio;
            target.z += (to.z - from.z) * ratio;
            Quaternionf delta = from.rotation().invert().mul(to.rotation());
            var angles = Transform.read(target).rotation().mul(delta).getEulerAnglesZYX(new Vector3f());
            target.setRotation(angles.x, angles.y, angles.z);
            target.xScale *= scaleRatio(from.sx, to.sx);
            target.yScale *= scaleRatio(from.sy, to.sy);
            target.zScale *= scaleRatio(from.sz, to.sz);
        }

        private static float scaleRatio(float before, float after) {
            return before > 0.0001F ? Mth.clamp(after / before, 0.0F, 4.0F) : 1.0F;
        }
    }
}
