package com.otto.djgun;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.UUIDUtil;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

final class Guidance implements BehaviorDriver {
    static final List<EntityType<?>> TYPES = List.of(EntityTypes.SHULKER_BULLET, EntityTypes.EYE_OF_ENDER,
        EntityTypes.EXPERIENCE_ORB, EntityTypes.TRIDENT);
    static final AttachmentType<java.util.UUID> RETURN_TO = AttachmentTypes.persistent("trident_return_to", UUIDUtil.CODEC);
    private final Entity host;
    private final EntityType<?> source;
    private final ServerLevel level;
    private final BlockPos structure;
    private LivingEntity target;
    private Direction heading;
    private int nextTurn;

    Guidance(Entity host, EntityType<?> source, ServerLevel level) {
        this.host = host;
        this.source = source;
        this.level = level;
        structure = source == EntityTypes.EYE_OF_ENDER
            ? level.findNearestMapStructure(StructureTags.EYE_OF_ENDER_LOCATED, host.blockPosition(), 100, false) : null;
    }

    static Entity tridentOwner(Entity host) {
        Entity owner = host instanceof TraceableEntity traceable ? traceable.getOwner() : null;
        return canReturnTo(host, owner) ? owner : null;
    }

    static boolean canReturnTo(Entity host, Entity target) {
        return target != null && target != host && target.level() == host.level() && target.isAlive() && !target.isSpectator();
    }

    public void tick() {
        Vec3 destination;
        double speed;
        if (source == EntityTypes.EYE_OF_ENDER) {
            if (structure == null) return;
            destination = Vec3.atCenterOf(structure).add(0, 8, 0);
            speed = 0.35;
        } else if (source == EntityTypes.TRIDENT) {
            Entity owner = tridentOwner(host);
            if (owner == null) {
                if (host.hasAttached(RETURN_TO)) owner = level.getPlayerByUUID(host.getAttached(RETURN_TO));
                else if (RandomAI.isAutomatic(host)) owner = level.getNearestPlayer(host, 32);
            }
            if (!canReturnTo(host, owner)) return;
            destination = owner.getEyePosition();
            speed = 0.45;
        } else {
            boolean bullet = source == EntityTypes.SHULKER_BULLET;
            double range = source == EntityTypes.EXPERIENCE_ORB ? 8 : 32;
            if (target == null || !target.isAlive() || target.isSpectator() || host.distanceToSqr(target) > range * range) {
                target = bullet ? level.getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(range),
                    e -> e != host && e.isAlive() && !e.isSpectator() && host.distanceToSqr(e) <= range * range)
                    .stream().min(Comparator.comparingDouble(host::distanceToSqr)).orElse(null)
                    : level.getNearestPlayer(host, range);
            }
            if (target == null) return;
            destination = target.position().add(0, target.getEyeHeight() * 0.5, 0);
            speed = bullet ? 0.24 : 0.32;
        }
        Vec3 delta = destination.subtract(host.position());
        Vec3 step = delta.normalize().scale(Math.min(speed, delta.length()));
        if (source == EntityTypes.SHULKER_BULLET && delta.lengthSqr() > 1) {
            if (heading == null || --nextTurn <= 0 || !level.isEmptyBlock(host.blockPosition().relative(heading))) {
                heading = java.util.Arrays.stream(Direction.values())
                    .filter(d -> level.isEmptyBlock(host.blockPosition().relative(d)))
                    .max(Comparator.comparingDouble(d -> delta.dot(Vec3.atLowerCornerOf(d.getUnitVec3i())))).orElse(null);
                nextTurn = 5;
            }
            if (heading != null) step = Vec3.atLowerCornerOf(heading.getUnitVec3i()).scale(speed);
        }
        BehaviorDriver.move(host, step);
        if (!(host instanceof Projectile)) host.setDeltaMovement(Vec3.ZERO);
    }
}
