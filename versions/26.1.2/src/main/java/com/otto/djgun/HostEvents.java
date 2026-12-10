package com.otto.djgun;

import com.mojang.logging.LogUtils;
import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/** Routes authoritative events from a tracked entity to its borrowed mob behavior. */
public final class HostEvents {
    private HostEvents() {}

    private static <T> T dispatch(Entity host, T fallback, Function<MobDriver, T> event) {
        if (!(host.level() instanceof ServerLevel) || MobDriver.hostFor(host) != null) return fallback;
        try {
            return EntityHosts.driver(host) instanceof MobDriver driver ? event.apply(driver) : fallback;
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Restoring entity {} after borrowed AI event failed", host.getUUID(), ex);
            EntityHosts.apply(host, null);
            return fallback;
        }
    }

    public static void hurt(Entity host, DamageSource source, float damage) {
        dispatch(host, null, driver -> {
            driver.hostHurt(source, damage);
            return null;
        });
    }

    public static void targetChanged(Mob host, LivingEntity target) {
        dispatch(host, null, driver -> {
            driver.hostTargetChanged(target);
            return null;
        });
    }

    public static void leashMovement(Entity host, boolean close) {
        dispatch(host, null, driver -> {
            driver.hostLeashMovement(close);
            return null;
        });
    }

    public static boolean playerTouch(Entity host, Player player) {
        return dispatch(host, false, driver -> driver.playerTouch(player));
    }

    public static InteractionResult interact(Entity host, Player player, InteractionHand hand) {
        if (host.level().isClientSide()) {
            return HostInteractionOffer.canPredict(host, player, hand) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
        }
        return dispatch(host, InteractionResult.PASS, driver -> driver.interact(player, hand));
    }

    public static void releaseInteractions(Entity host) {
        HostInteractionState.release(host);
    }
}
