package com.otto.djgun.common;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToIntBiFunction;

/** Chooses an AI source from a version's ordered registry IDs. */
public final class RandomAssignments<K> {
    public enum RandomMode {
        OFF, SWAP, SHUFFLE;

        public String commandName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record RandomSettings(RandomMode mode, boolean includeNoAI, boolean splitItems, boolean perEntity) {}

    public record Overrides<K>(Map<K, K> byType, K allMobs, K allEntities) {
        K source(K entityId, boolean mob) {
            K exact = byType.get(entityId);
            if (exact != null) return exact;
            if (mob && allMobs != null) return allMobs;
            return allEntities;
        }
    }

    private final List<K> sources;
    private final Set<K> nativeTypes;
    private final Set<K> blockedEntities;
    private final Overrides<K> overrides;
    private final Map<K, K> pairs = new HashMap<>();
    private final Map<K, K> byType = new HashMap<>();
    private final Map<K, K> byItem = new HashMap<>();
    private final ToIntBiFunction<String, Integer> rollIndex;

    public RandomAssignments(List<K> catalog, Set<K> blockedEntities, Set<K> blockedSources, Overrides<K> overrides,
                             Predicate<K> mobSource, long seed, ToIntBiFunction<String, Integer> rollIndex) {
        nativeTypes = Set.copyOf(catalog);
        this.blockedEntities = Set.copyOf(blockedEntities);
        this.rollIndex = rollIndex;
        sources = catalog.stream().filter(id -> !blockedSources.contains(id)).toList();
        var allowedSources = Set.copyOf(sources);
        var allowedOverrides = new HashMap<K, K>();
        overrides.byType().forEach((host, source) -> {
            if (allowedSources.contains(source)) allowedOverrides.put(host, source);
        });
        this.overrides = new Overrides<>(allowedOverrides,
            overrides.allMobs() != null && allowedSources.contains(overrides.allMobs()) ? overrides.allMobs() : null,
            overrides.allEntities() != null && allowedSources.contains(overrides.allEntities()) ? overrides.allEntities() : null);

        var order = new ArrayList<K>();
        for (var id : sources) {
            if (!blockedEntities.contains(id) && this.overrides.source(id, mobSource.test(id)) == null) order.add(id);
        }
        Collections.shuffle(order, new SplittableRandom(seed));
        for (int i = 0; i + 1 < order.size(); i += 2) {
            var first = order.get(i);
            var second = order.get(i + 1);
            pairs.put(first, second);
            pairs.put(second, first);
        }
        if (order.size() % 2 != 0) {
            var last = order.getLast();
            pairs.put(last, last);
        }
    }

    public K source(K entityId, boolean mob, UUID uuid, K droppedItemId, RandomSettings settings) {
        if (sources.isEmpty() || blockedEntities.contains(entityId)) return null;
        var override = overrides.source(entityId, mob);
        if (override != null) return override;
        if (!settings.includeNoAI() && !nativeTypes.contains(entityId)) return null;
        if (settings.perEntity()) return draw("instance/" + uuid);
        var partner = pairs.get(entityId);
        if (settings.mode() == RandomMode.SWAP && partner != null) return partner;
        if (settings.splitItems() && droppedItemId != null) {
            return byItem.computeIfAbsent(droppedItemId, item -> draw("item/" + item));
        }
        return byType.computeIfAbsent(entityId, id -> draw("entity/" + id));
    }

    private K draw(String key) {
        return sources.get(rollIndex.applyAsInt(key, sources.size()));
    }
}
