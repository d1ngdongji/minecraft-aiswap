package com.otto.djgun;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.resources.Identifier;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.AttachmentType;

/** Stores the player-owned parts of a borrowed interaction with the tracked host. */
record HostInteractionState(ItemStack held, ItemStack carried, Optional<UUID> player, boolean sitting, long barterTicks) {
    private static final HostInteractionState EMPTY = new HostInteractionState(ItemStack.EMPTY, ItemStack.EMPTY, Optional.empty(), false, 0);
    private static final Codec<HostInteractionState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        ItemStack.OPTIONAL_CODEC.optionalFieldOf("held", ItemStack.EMPTY).forGetter(HostInteractionState::held),
        ItemStack.OPTIONAL_CODEC.optionalFieldOf("carried", ItemStack.EMPTY).forGetter(HostInteractionState::carried),
        UUIDUtil.CODEC.optionalFieldOf("player").forGetter(HostInteractionState::player),
        Codec.BOOL.optionalFieldOf("sitting", false).forGetter(HostInteractionState::sitting),
        Codec.LONG.optionalFieldOf("barter_ticks", 0L).forGetter(HostInteractionState::barterTicks)
    ).apply(instance, HostInteractionState::new));
    static final AttachmentType<HostInteractionState> DATA = AttachmentType.builder(() -> EMPTY)
        .serialize(CODEC.fieldOf("interaction")).build();

    static final AttachmentType<Map<Identifier, HostInteractionState>> OVERLAY_DATA =
        AttachmentType.<Map<Identifier, HostInteractionState>>builder(Map::of)
            .serialize(Codec.unboundedMap(Identifier.CODEC, CODEC).fieldOf("interactions")).build();

    static void load(Entity host, Mob donor, Identifier overlayId) {
        HostInteractionState state = recorded(host, overlayId);
        if (state == EMPTY) return;
        if (donor instanceof Allay allay) {
            allay.setItemSlot(EquipmentSlot.MAINHAND, state.held.copy());
            allay.getInventory().setItem(0, state.carried.copy());
            allay.getBrain().setMemory(MemoryModuleType.LIKED_PLAYER, state.player);
        } else if (donor instanceof Piglin piglin && !state.held.isEmpty()) {
            piglin.setItemSlot(EquipmentSlot.OFFHAND, state.held.copy());
            if (state.barterTicks > 0) {
                piglin.getBrain().setMemoryWithExpiry(MemoryModuleType.ADMIRING_ITEM, true, state.barterTicks);
            }
        } else if (donor instanceof TamableAnimal pet && state.player.isPresent()) {
            pet.setTame(true, true);
            pet.setOwnerReference(EntityReference.of(state.player.get()));
            pet.setOrderedToSit(state.sitting);
        }
    }

    static void save(Entity host, Mob donor, boolean mirroredOwner, Identifier overlayId) {
        HostInteractionState previous = recorded(host, overlayId);
        HostInteractionState state;
        if (donor instanceof Allay allay) {
            state = new HostInteractionState(allay.getMainHandItem(), allay.getInventory().getItem(0),
                allay.getBrain().getMemory(MemoryModuleType.LIKED_PLAYER), false, 0);
        } else if (donor instanceof Piglin piglin) {
            ItemStack offhand = piglin.getOffhandItem();
            state = offhand.isPiglinCurrency()
                ? new HostInteractionState(offhand, ItemStack.EMPTY, Optional.empty(), false,
                    piglin.getBrain().getTimeUntilExpiry(MemoryModuleType.ADMIRING_ITEM))
                : EMPTY;
        } else if (donor instanceof TamableAnimal pet && !mirroredOwner && pet.getOwnerReference() != null) {
            state = new HostInteractionState(ItemStack.EMPTY, ItemStack.EMPTY,
                Optional.of(pet.getOwnerReference().getUUID()), pet.isOrderedToSit(), 0);
        } else {
            state = EMPTY;
        }
        if (ItemStack.matches(previous.held, state.held) && ItemStack.matches(previous.carried, state.carried)
            && previous.player.equals(state.player) && previous.sitting == state.sitting
            && previous.barterTicks == state.barterTicks) return;
        boolean empty = state.held.isEmpty() && state.carried.isEmpty() && state.player.isEmpty();
        var saved = empty ? EMPTY : new HostInteractionState(
            state.held.copy(), state.carried.copy(), state.player, state.sitting, state.barterTicks);
        if (overlayId != null) {
            var states = new HashMap<>(overlayStates(host));
            if (empty) states.remove(overlayId);
            else states.put(overlayId, saved);
            setOverlayStates(host, states);
        } else if (empty) {
            host.removeData(DATA);
        } else {
            host.setData(DATA, saved);
        }
    }

    private static HostInteractionState recorded(Entity host, Identifier overlayId) {
        if (overlayId != null) return overlayStates(host).getOrDefault(overlayId, EMPTY);
        return host.hasData(DATA) ? host.getData(DATA) : EMPTY;
    }

    private static Map<Identifier, HostInteractionState> overlayStates(Entity host) {
        return host.hasData(OVERLAY_DATA) ? host.getData(OVERLAY_DATA) : Map.of();
    }

    private static void setOverlayStates(Entity host, Map<Identifier, HostInteractionState> states) {
        if (states.isEmpty()) host.removeData(OVERLAY_DATA);
        else host.setData(OVERLAY_DATA, Map.copyOf(states));
    }

    static void releaseOverlay(Entity host, Identifier id) {
        if (!(host.level() instanceof ServerLevel level) || !overlayStates(host).containsKey(id)) return;
        var states = new HashMap<>(overlayStates(host));
        var state = states.remove(id);
        setOverlayStates(host, states);
        dropItems(host, level, state);
    }

    static void releaseOverlays(Entity host) {
        if (!(host.level() instanceof ServerLevel level) || !host.hasData(OVERLAY_DATA)) return;
        host.removeData(OVERLAY_DATA).values().forEach(state -> dropItems(host, level, state));
    }

    static void release(Entity host) {
        if (!(host.level() instanceof ServerLevel level) || !host.hasData(DATA)) return;
        dropItems(host, level, host.removeData(DATA));
    }

    private static void dropItems(Entity host, ServerLevel level, HostInteractionState state) {
        if (!state.held.isEmpty()) EntityHosts.preventSpawnLoop(host, host.spawnAtLocation(level, state.held));
        if (!state.carried.isEmpty()) EntityHosts.preventSpawnLoop(host, host.spawnAtLocation(level, state.carried));
    }
}
