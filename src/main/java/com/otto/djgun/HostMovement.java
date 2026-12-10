package com.otto.djgun;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.attachment.AttachmentType;

/**
 * Marks a host as driven by server-side AI so the client stops predicting its own movement.
 *
 * <p>26.3 gates this on {@code Entity#getMoveSimulationType()}; 26.1.2 has no such classification, so
 * the port always marks driven hosts and re-syncs their position and velocity every tick instead.
 */
public final class HostMovement {
    static final AttachmentType<Boolean> SERVER_DRIVEN = AttachmentType.builder(() -> false)
        .sync(ByteBufCodecs.BOOL).build();

    private HostMovement() {}

    public static boolean isServerDriven(Entity entity) {
        return entity.hasData(SERVER_DRIVEN);
    }

    public static void syncDriverMovement(Entity entity) {
        if (!isServerDriven(entity)) {
            entity.setData(SERVER_DRIVEN, true);
            entity.needsSync = true;
            entity.hurtMarked = true;
        } else if (!entity.position().equals(entity.oldPosition()) || entity.getYRot() != entity.yRotO) {
            // Send the AI's path promptly instead of waiting for the host type's usual interval.
            entity.needsSync = true;
        }
    }

    public static void restorePrediction(Entity entity) {
        if (isServerDriven(entity)) {
            entity.removeData(SERVER_DRIVEN);
            entity.needsSync = true;
            entity.hurtMarked = true;
        }
    }

    public interface ClientTick {
        void aiswap$tickWithoutPrediction(Runnable tick);
    }
}
