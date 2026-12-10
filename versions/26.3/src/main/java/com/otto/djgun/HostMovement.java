package com.otto.djgun;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoveSimulationType;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class HostMovement {
    static final AttachmentType<Boolean> SERVER_DRIVEN = AttachmentType.builder(() -> false)
        .sync(ByteBufCodecs.BOOL).build();

    private HostMovement() {}

    public static boolean isServerDriven(Entity entity) {
        return entity.hasData(SERVER_DRIVEN);
    }

    public static void syncDriverMovement(Entity entity) {
        if (entity.getMoveSimulationType() != MoveSimulationType.SERVER_AND_CLIENT) {
            restorePrediction(entity);
            return;
        }
        if (!isServerDriven(entity)) {
            entity.setData(SERVER_DRIVEN, true);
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
            entity.removeData(SERVER_DRIVEN);
            entity.needsSync = true;
            entity.syncVelocity = true;
        }
    }

    public interface ClientTick {
        void aiswap$tickWithoutPrediction(Runnable tick);
    }
}
