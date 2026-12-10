package com.otto.djgun;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoveSimulationType;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

public final class HostMovement {
    static final AttachmentType<Boolean> SERVER_DRIVEN = AttachmentTypes.synchronizedData("server_driven_movement",
        () -> false, ByteBufCodecs.BOOL);

    private HostMovement() {}

    public static boolean isServerDriven(Entity entity) {
        return entity.hasAttached(SERVER_DRIVEN);
    }

    public static void syncDriverMovement(Entity entity) {
        if (entity.getMoveSimulationType() != MoveSimulationType.SERVER_AND_CLIENT) {
            restorePrediction(entity);
            return;
        }
        if (!isServerDriven(entity)) {
            entity.setAttached(SERVER_DRIVEN, true);
            entity.needsSync = true;
            entity.syncVelocity = true;
        } else if (!entity.position().equals(entity.oldPosition())
            || entity.getYRot() != entity.yRotO || entity.getXRot() != entity.xRotO) {
            // Send the AI's path promptly instead of waiting for the host type's usual interval.
            entity.needsSync = true;
        }
    }

    public static void restorePrediction(Entity entity) {
        if (isServerDriven(entity)) {
            entity.removeAttached(SERVER_DRIVEN);
            entity.needsSync = true;
            entity.syncVelocity = true;
        }
    }

    public interface ClientTick {
        void aiswap$tickWithoutPrediction(Runnable tick);
    }
}
