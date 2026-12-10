package com.otto.djgun;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Lets the administrative {@code /aiswap apply} path run from the server console or RCON.
 *
 * <p>The 26.3 original always resolved a player, both to send the result message and to remember who
 * assigned a trident's return target. On a dedicated server that makes the command unusable headless,
 * so the port falls back to command feedback and a nil owner.
 */
final class ConsoleAccess {
    private ConsoleAccess() {}

    static UUID playerId(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer player ? player.getUUID() : new UUID(0L, 0L);
    }

    static void send(CommandSourceStack source, Component message) {
        if (source.getEntity() instanceof ServerPlayer player) {
            player.sendSystemMessage(message);
        } else {
            source.sendSuccess(() -> message, false);
        }
    }
}
