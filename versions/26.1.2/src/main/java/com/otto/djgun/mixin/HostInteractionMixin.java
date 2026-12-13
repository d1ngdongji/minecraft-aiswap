package com.otto.djgun.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otto.djgun.EntityHosts;
import com.otto.djgun.HostEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class HostInteractionMixin {
    @WrapOperation(method = "touch", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;playerTouch(Lnet/minecraft/world/entity/player/Player;)V"))
    private void aiswap$playerTouch(Entity host, Player player, Operation<Void> original) {
        if (!(host instanceof Mob) || EntityHosts.keepsNativeAi(host)) {
            original.call(host, player);
            HostEvents.playerTouch(host, player);
        } else if (!HostEvents.playerTouch(host, player)) {
            original.call(host, player);
        }
    }

    @WrapOperation(method = "interactOn", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult aiswap$interact(Entity host, Player player, InteractionHand hand, Vec3 location,
        Operation<InteractionResult> original) {
        InteractionResult result = original.call(host, player, hand, location);
        return result == InteractionResult.PASS ? HostEvents.interact(host, player, hand) : result;
    }
}
