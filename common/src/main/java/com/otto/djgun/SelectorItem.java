package com.otto.djgun;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

final class SelectorItem extends Item {
    SelectorItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (TestMenu.canTest(serverPlayer.createCommandSourceStack())) {
                TestMenu.nearby(serverPlayer, 1, false);
            } else {
                serverPlayer.sendSystemMessage(Component.literal("需要游戏管理员权限才能使用 AI 选择器。"));
            }
        }
        return InteractionResult.SUCCESS;
    }
}
