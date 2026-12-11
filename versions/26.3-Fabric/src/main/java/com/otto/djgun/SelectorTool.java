package com.otto.djgun;

import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

final class SelectorTool {
    static final Item TOOL = registerItem();

    private SelectorTool() {}

    static void register() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
            .register(entries -> entries.accept(TOOL));
        UseEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            if (!player.getItemInHand(hand).is(TOOL) || !EntityHosts.selectable(target)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer serverPlayer) {
                if (!TestMenu.canTest(serverPlayer.createCommandSourceStack())) {
                    serverPlayer.sendSystemMessage(net.minecraft.network.chat.Component.literal("需要游戏管理员权限才能更换实体 AI。"));
                } else {
                    TestMenu.profiles(serverPlayer, target, 1);
                }
            }
            return InteractionResult.SUCCESS;
        });
    }

    private static Item registerItem() {
        Identifier id = Identifier.fromNamespaceAndPath(AISwap.MODID, "ai_selector");
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        Item item = new Item(new Item.Properties().setId(key).stacksTo(1));
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }
}
