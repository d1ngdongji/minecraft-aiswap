package com.otto.djgun;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Sends command feedback to a player, the server console, or RCON. */
final class ConsoleAccess {
    private ConsoleAccess() {}

    static int showHelp(CommandSourceStack source) {
        send(source, Component.literal("/aiswap rule\n/aiswap apply <entity_uuid> <source_id|restore>"));
        return 1;
    }

    static void send(CommandSourceStack source, Component message) {
        if (source.getEntity() instanceof ServerPlayer player) {
            player.sendSystemMessage(message);
        } else {
            source.sendSuccess(() -> message, false);
        }
    }
}
