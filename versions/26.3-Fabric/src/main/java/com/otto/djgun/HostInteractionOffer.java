package com.otto.djgun;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

/** Lets the client stop after sending a borrowed interaction instead of also using the held item. */
record HostInteractionOffer(int flags, List<Item> food, Optional<UUID> owner) {
    private static final int ALLAY_GIVE = 1;
    private static final int ALLAY_TAKE = 2;
    private static final int ALLAY_DANCING = 4;
    private static final int TAME_WOLF = 8;
    private static final int TAME_PARROT = 16;
    private static final HostInteractionOffer EMPTY = new HostInteractionOffer(0, List.of(), Optional.empty());
    private static final StreamCodec<RegistryFriendlyByteBuf, HostInteractionOffer> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, HostInteractionOffer::flags,
        ByteBufCodecs.registry(Registries.ITEM).apply(ByteBufCodecs.list()), HostInteractionOffer::food,
        UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs::optional), HostInteractionOffer::owner,
        HostInteractionOffer::new);
    static final AttachmentType<HostInteractionOffer> DATA = AttachmentTypes.synchronizedData("driver_interaction_offer",
        () -> EMPTY, CODEC);

    static void sync(Entity host, Mob donor, List<Item> food) {
        int flags = 0;
        if (donor instanceof Allay allay) {
            flags = allay.hasItemInHand() ? ALLAY_TAKE : ALLAY_GIVE;
            if (allay.isDancing()) flags |= ALLAY_DANCING;
        }
        Optional<UUID> owner = Optional.empty();
        if (donor instanceof TamableAnimal pet && !(host instanceof TamableAnimal body && body.isTame())) {
            if (pet.getOwnerReference() != null) owner = Optional.of(pet.getOwnerReference().getUUID());
            if (donor instanceof Wolf && !pet.isTame()) flags |= TAME_WOLF;
            if (donor instanceof Parrot && !pet.isTame()) flags |= TAME_PARROT;
        }
        var next = new HostInteractionOffer(flags, food, owner);
        if (next.equals(EMPTY)) clear(host);
        else if (!host.hasAttached(DATA) || !next.equals(host.getAttached(DATA))) host.setAttached(DATA, next);
    }

    static boolean canPredict(Entity host, Player player, InteractionHand hand) {
        if (!host.hasAttached(DATA)) return false;
        var offer = host.getAttached(DATA);
        var item = player.getItemInHand(hand);
        if (item.isEmpty()) {
            return hand == InteractionHand.MAIN_HAND && offer.has(ALLAY_TAKE)
                || offer.owner.filter(player.getUUID()::equals).isPresent();
        }
        return offer.has(ALLAY_GIVE) && !(offer.has(ALLAY_DANCING) && item.is(ItemTags.DUPLICATES_ALLAYS))
            || offer.has(TAME_WOLF) && item.is(Items.BONE)
            || offer.has(TAME_PARROT) && item.is(ItemTags.PARROT_FOOD)
            || offer.food.contains(item.getItem());
    }

    private boolean has(int bit) {
        return (flags & bit) != 0;
    }

    static void clear(Entity host) {
        if (host.hasAttached(DATA)) host.removeAttached(DATA);
    }
}
