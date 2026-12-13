package com.otto.djgun;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.attachment.AttachmentType;

final class SelectorTool {
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AISwap.MODID);
    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, AISwap.MODID);
    static final java.util.function.Supplier<Item> TOOL = ITEMS.registerItem("ai_selector", SelectorItem::new);

    static void register(IEventBus bus) {
        ATTACHMENTS.register("object_ai", () -> EntityHosts.SOURCE);
        ATTACHMENTS.register("object_ai_started", () -> EntityHosts.AI_STARTED);
        ATTACHMENTS.register("random_ai", () -> RandomAI.SELECTION);
        ATTACHMENTS.register("ai_overlays", () -> EntityHosts.OVERLAYS);
        ATTACHMENTS.register("overlay_rule", () -> EntityHosts.OVERLAY_RULE);
        ATTACHMENTS.register("overlay_target_authority", () -> EntityHosts.TARGET_AUTHORITY);
        ATTACHMENTS.register("overlay_native", () -> EntityHosts.OVERLAY_NATIVE);
        ATTACHMENTS.register("overlay_interactions", () -> HostInteractionState.OVERLAY_DATA);
        ATTACHMENTS.register("driver", () -> EntityHosts.STATE);
        ATTACHMENTS.register("driver_interaction", () -> HostInteractionState.DATA);
        ATTACHMENTS.register("driver_interaction_offer", () -> HostInteractionOffer.DATA);
        ATTACHMENTS.register("server_driven_movement", () -> HostMovement.SERVER_DRIVEN);
        ATTACHMENTS.register("driver_presentation", () -> DriverPresentation.STATE);
        ATTACHMENTS.register("driver_bones", () -> DriverBoneState.STATE);
        ATTACHMENTS.register("guardian_beam", () -> DriverBeam.STATE);
        ATTACHMENTS.register("explosion_local_start", () -> ExplosionAnimationData.LOCAL_START);
        ATTACHMENTS.register("explosion_fuse", () -> ExplosionAnimationData.FUSE);
        ATTACHMENTS.register("driver_name", () -> DriverNameTag.SOURCE);
        ATTACHMENTS.register(bus);
        ITEMS.register(bus);
        bus.addListener(SelectorTool::addToTab);
        NeoForge.EVENT_BUS.addListener(SelectorTool::interact);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityHosts::projectileImpact);
        NeoForge.EVENT_BUS.addListener(EntityHosts::tick);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(TOOL.get());
    }

    private static void interact(PlayerInteractEvent.EntityInteract event) {
        if (!event.getItemStack().is(TOOL.get()) || !EntityHosts.selectable(event.getTarget())) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            if (!TestMenu.canTest(player.createCommandSourceStack())) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("需要游戏管理员权限才能更换实体 AI。"));
            } else {
                TestMenu.profiles(player, event.getTarget(), 1);
            }
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
}
