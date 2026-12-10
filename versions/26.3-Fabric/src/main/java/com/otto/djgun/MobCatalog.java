package com.otto.djgun;

import com.mojang.logging.LogUtils;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class MobCatalog {
    private static final Map<ServerLevel, List<EntityType<?>>> TYPES = new WeakHashMap<>();
    private static final Map<ServerLevel, Map<EntityType<?>, List<Item>>> FOOD = new WeakHashMap<>();
    private static final EntitySpawnRequest PROBE = new EntitySpawnRequest(EntitySpawnReason.LOAD, true);

    private MobCatalog() {}

    public static List<EntityType<?>> types(ServerLevel level) {
        return TYPES.computeIfAbsent(level, world -> java.util.stream.Stream.concat(Guidance.TYPES.stream(), BuiltInRegistries.ENTITY_TYPE.stream()
            .filter(DefaultAttributes::hasSupplier)
            .filter(type -> isMob(type, world)))
            .sorted(Comparator.comparing(EntityType::getKey))
            .toList());
    }

    private static boolean isMob(EntityType<?> type, ServerLevel level) {
        try {
            return create(type, level) != null;
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Cannot create AI source {}", EntityType.getKey(type), ex);
            return false;
        }
    }

    static Mob create(EntityType<?> type, ServerLevel level) {
        // A factory probe is never added to the level. Spawn restrictions, including
        // peaceful difficulty, do not determine which AI a mob can borrow.
        return type.create(level, PROBE) instanceof Mob mob ? mob : null;
    }

    static List<Item> foodItems(Mob donor, ServerLevel level) {
        if (!(donor instanceof Animal animal)) return List.of();
        return FOOD.computeIfAbsent(level, ignored -> new HashMap<>()).computeIfAbsent(donor.getType(),
            ignored -> BuiltInRegistries.ITEM.stream().filter(item -> animal.isFood(new ItemStack(item))).toList());
    }
}
