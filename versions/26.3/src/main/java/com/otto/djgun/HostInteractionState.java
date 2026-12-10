package com.otto.djgun;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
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
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.AttachmentType;

/** Stores the player-owned parts of a borrowed interaction with the tracked host. */
record HostInteractionState(ItemStack held, ItemStack carried, Optional<UUID> player, boolean sitting) {
    private static final HostInteractionState EMPTY = new HostInteractionState(ItemStack.EMPTY, ItemStack.EMPTY, Optional.empty(), false);
    private static final Codec<HostInteractionState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        ItemStack.OPTIONAL_CODEC.optionalFieldOf("held", ItemStack.EMPTY).forGetter(HostInteractionState::held),
        ItemStack.OPTIONAL_CODEC.optionalFieldOf("carried", ItemStack.EMPTY).forGetter(HostInteractionState::carried),
        UUIDUtil.CODEC.optionalFieldOf("player").forGetter(HostInteractionState::player),
        Codec.BOOL.optionalFieldOf("sitting", false).forGetter(HostInteractionState::sitting)
    ).apply(instance, HostInteractionState::new));
    static final AttachmentType<HostInteractionState> DATA = AttachmentType.builder(() -> EMPTY)
        .serialize(CODEC.fieldOf("interaction")).build();

    static void load(Entity host, Mob donor) {
        if (!host.hasData(DATA)) return;
        HostInteractionState state = host.getData(DATA);
        if (donor instanceof Allay allay) {
            allay.setItemSlot(EquipmentSlot.MAINHAND, state.held.copy());
            allay.getInventory().setItem(0, state.carried.copy());
            allay.getBrain().setMemory(MemoryModuleType.LIKED_PLAYER, state.player);
        } else if (donor instanceof TamableAnimal pet && state.player.isPresent()) {
            pet.setTame(true, true);
            pet.setOwnerReference(EntityReference.of(state.player.get()));
            pet.setOrderedToSit(state.sitting);
        }
    }

    static void save(Entity host, Mob donor, boolean mirroredOwner) {
        HostInteractionState previous = host.hasData(DATA) ? host.getData(DATA) : EMPTY;
        HostInteractionState state;
        if (donor instanceof Allay allay) {
            state = new HostInteractionState(allay.getMainHandItem(), allay.getInventory().getItem(0),
                allay.getBrain().getMemory(MemoryModuleType.LIKED_PLAYER), false);
        } else if (donor instanceof TamableAnimal pet && !mirroredOwner && pet.getOwnerReference() != null) {
            state = new HostInteractionState(ItemStack.EMPTY, ItemStack.EMPTY,
                Optional.of(pet.getOwnerReference().getUUID()), pet.isOrderedToSit());
        } else {
            state = EMPTY;
        }
        if (ItemStack.matches(previous.held, state.held) && ItemStack.matches(previous.carried, state.carried)
            && previous.player.equals(state.player) && previous.sitting == state.sitting) return;
        if (state.held.isEmpty() && state.carried.isEmpty() && state.player.isEmpty()) {
            host.removeData(DATA);
        } else {
            host.setData(DATA, new HostInteractionState(state.held.copy(), state.carried.copy(), state.player, state.sitting));
        }
    }

    static void release(Entity host) {
        if (!(host.level() instanceof ServerLevel level) || !host.hasData(DATA)) return;
        HostInteractionState state = host.removeData(DATA);
        if (!state.held.isEmpty()) EntityHosts.preventSpawnLoop(host, host.spawnAtLocation(level, state.held));
        if (!state.carried.isEmpty()) EntityHosts.preventSpawnLoop(host, host.spawnAtLocation(level, state.carried));
    }
}
