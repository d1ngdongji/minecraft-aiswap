package com.otto.djgun.mixin;

import com.otto.djgun.MobDriver;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Level.class)
abstract class DriverQueryMixin {
    @ModifyVariable(method = {
        "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
        "getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;Ljava/util/List;I)V"
    }, at = @At("HEAD"), argsOnly = true, index = 3)
    private Predicate<Entity> aiswap$excludeHost(Predicate<Entity> selector) {
        return MobDriver.excludeHost(selector);
    }
}
