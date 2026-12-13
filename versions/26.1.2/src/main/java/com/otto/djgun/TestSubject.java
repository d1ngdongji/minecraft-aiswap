package com.otto.djgun;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

public interface TestSubject {
    EntityType<?> aiswap$current();
    void aiswap$apply(EntityType<?> type);
    BehaviorDriver aiswap$driver();
    void aiswap$resetBodyAi();
    InteractionResult aiswap$interact(Player player, InteractionHand hand);
    boolean aiswap$tickDriver();
    void aiswap$releaseDriver();
}
