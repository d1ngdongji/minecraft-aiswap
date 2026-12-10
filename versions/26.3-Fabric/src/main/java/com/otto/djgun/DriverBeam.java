package com.otto.djgun;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Guardian;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

/** The vanilla guardian beam is tracked by target and charge phase, including for newly tracking clients. */
public record DriverBeam(int targetId, long startedAt, int duration) {
    public static final AttachmentType<DriverBeam> STATE = AttachmentTypes.synchronizedData("guardian_beam",
        () -> new DriverBeam(0, 0, 1), StreamCodec.composite(ByteBufCodecs.VAR_INT, DriverBeam::targetId,
            ByteBufCodecs.VAR_LONG, DriverBeam::startedAt, ByteBufCodecs.VAR_INT, DriverBeam::duration, DriverBeam::new));

    static void sync(Entity host, Mob donor) {
        if (!(donor instanceof Guardian guardian)) return;
        var target = guardian.getActiveAttackTarget();
        if (target == null || !target.isAlive()) {
            clear(host);
        } else if (!host.hasAttached(STATE) || host.getAttached(STATE).targetId != target.getId()) {
            host.setAttached(STATE, new DriverBeam(target.getId(), host.level().getGameTime(), guardian.getAttackDuration()));
        }
    }

    public static void clear(Entity host) {
        if (host.hasAttached(STATE)) host.removeAttached(STATE);
    }
}
