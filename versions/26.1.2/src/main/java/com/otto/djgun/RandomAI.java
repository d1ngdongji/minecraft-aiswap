package com.otto.djgun;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otto.djgun.common.RandomAssignments;
import com.otto.djgun.common.RandomAssignments.RandomMode;
import com.otto.djgun.common.RandomAssignments.RandomSettings;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

final class RandomAI {
    // An empty value opts the entity out of automatic assignment.
    // A source ID records the automatic choice even if its driver has since failed.
    static final AttachmentType<String> SELECTION = AttachmentType.builder(() -> "")
        .serialize(Codec.STRING.fieldOf("source")).build();
    private static final Map<MinecraftServer, RandomAI> SERVERS = new HashMap<>();
    private static final long SEED_SALT = 0x4149537761704149L;

    private Set<Entity> joining = new LinkedHashSet<>();
    private boolean refreshLoaded;
    private boolean checkedInitialOverlayRules;
    private RandomAssignments<Identifier> assignments;

    static void entityJoining(EntityJoinLevelEvent event) {
        var entity = event.getEntity();
        if (event.getLevel() instanceof ServerLevel level && EntityHosts.selectable(entity)
            && (AISwapRules.randomMode(level.getGameRules()) != RandomMode.OFF || isAutomatic(entity)
                || EntityHosts.overlayRuleAssignment(entity) != null || OverlayRules.load(level.getServer()).hasRules())) {
            forServer(level.getServer()).joining.add(entity);
        }
    }

    static void rulesChanged(MinecraftServer server) {
        forServer(server).refreshAssignments();
    }

    static void reroll(MinecraftServer server) {
        var overworld = server.overworld();
        var rerolls = overworld.getDataStorage().computeIfAbsent(Rerolls.TYPE);
        rerolls.startInterval(AISwapRules.activeRerollDays(server.getGameRules()), overworld.getOverworldClockTime());
        forServer(server).advanceRerolls(rerolls, 1);
        ChunkDiagnostics.rerolled(server, rerolls.count, 1, "manual");
    }

    static void rerollScheduleChanged(MinecraftServer server) {
        var overworld = server.overworld();
        if (overworld == null) return;
        int days = AISwapRules.activeRerollDays(server.getGameRules());
        var storage = overworld.getDataStorage();
        var rerolls = days == 0 ? storage.get(Rerolls.TYPE) : storage.computeIfAbsent(Rerolls.TYPE);
        if (rerolls != null && rerolls.intervalDays != days) {
            rerolls.startInterval(days, overworld.getOverworldClockTime());
        }
    }

    static void beforeServerTick(ServerTickEvent.Pre event) {
        var server = event.getServer();
        var overworld = server.overworld();
        if (overworld != null) {
            int days = AISwapRules.activeRerollDays(server.getGameRules());
            if (days > 0) checkScheduledReroll(overworld, days);
        }

        var randomAI = overworld == null ? SERVERS.get(server) : forServer(server);
        if (overworld != null && !randomAI.checkedInitialOverlayRules) {
            randomAI.checkedInitialOverlayRules = true;
            if (OverlayRules.load(server).hasRules()) randomAI.refreshLoaded = true;
        }
        if (randomAI != null && (randomAI.refreshLoaded || !randomAI.joining.isEmpty())) {
            randomAI.update(server);
        }
    }

    static void serverStopped(ServerStoppedEvent event) {
        SERVERS.remove(event.getServer());
    }

    static void manualOverride(Entity entity, MinecraftServer server) {
        if (AISwapRules.randomMode(server.getGameRules()) == RandomMode.OFF) {
            entity.removeData(SELECTION);
        } else {
            suppressAutomatic(entity);
        }
    }

    static void suppressAutomatic(Entity entity) {
        entity.setData(SELECTION, "");
    }

    static boolean isSuppressed(Entity entity) {
        return entity.hasData(SELECTION) && entity.getData(SELECTION).isEmpty();
    }

    static void clearSelection(Entity entity) {
        if (entity.hasData(SELECTION)) entity.removeData(SELECTION);
    }

    static void queue(Entity entity, MinecraftServer server) {
        forServer(server).joining.add(entity);
    }

    static boolean isAutomatic(Entity entity) {
        return entity.hasData(SELECTION) && !entity.getData(SELECTION).isEmpty();
    }

    private static RandomAI forServer(MinecraftServer server) {
        return SERVERS.computeIfAbsent(server, ignored -> new RandomAI());
    }

    private static void checkScheduledReroll(ServerLevel overworld, int days) {
        var rerolls = overworld.getDataStorage().computeIfAbsent(Rerolls.TYPE);
        long now = overworld.getOverworldClockTime();
        if (rerolls.intervalDays != days || now < rerolls.intervalStart) {
            rerolls.startInterval(days, now);
            return;
        }

        long intervalTicks = (long) days * SharedConstants.TICKS_PER_GAME_DAY;
        long elapsed = now - rerolls.intervalStart;
        long intervals = Long.divideUnsigned(elapsed, intervalTicks);
        if (intervals > 0) {
            // A time skip can cross several intervals. Only apply the final assignment.
            rerolls.intervalStart = now - Long.remainderUnsigned(elapsed, intervalTicks);
            var server = overworld.getServer();
            forServer(server).advanceRerolls(rerolls, intervals);
            ChunkDiagnostics.rerolled(server, rerolls.count, intervals, "scheduled");
        }
    }

    private void advanceRerolls(Rerolls rerolls, long rounds) {
        rerolls.count += rounds;
        rerolls.setDirty();
        refreshAssignments();
    }

    private void refreshAssignments() {
        assignments = null;
        refreshLoaded = true;
    }

    private void update(MinecraftServer server) {
        var settings = AISwapRules.randomSettings(server.getGameRules());
        if (settings.mode() != RandomMode.OFF && assignments == null) {
            var overworld = server.overworld();
            var rerolls = overworld.getDataStorage().get(Rerolls.TYPE);
            long count = rerolls == null ? 0 : rerolls.count;
            long seed = overworld.getSeed() ^ SEED_SALT ^ RandomSupport.mixStafford13(count);
            var catalog = MobCatalog.types(overworld).stream().map(EntityType::getKey).toList();
            var guidanceSources = Guidance.TYPES.stream().map(EntityType::getKey).collect(Collectors.toUnmodifiableSet());
            var restrictions = RandomAIRestrictions.load(server);
            var rolls = new XoroshiroRandomSource(seed).forkPositional();
            assignments = new RandomAssignments<>(catalog, restrictions.blockedEntities(), restrictions.blockedSources(),
                restrictions.overrides(), id -> !guidanceSources.contains(id), seed,
                (key, bound) -> rolls.fromHashOf(key).nextInt(bound));
        }
        var currentAssignments = assignments;

        // Apply outside EntityJoinLevelEvent, where chunks can still be loading.
        var pending = joining;
        joining = new LinkedHashSet<>();
        if (refreshLoaded) {
            refreshLoaded = false;
            for (var level : server.getAllLevels()) {
                for (var entity : level.getAllEntities()) pending.add(entity);
            }
            ChunkDiagnostics.assignmentsRefreshed(server, settings.mode().commandName(), pending.size());
        }
        var overlayRules = OverlayRules.load(server);
        for (var entity : pending) updateEntity(entity, settings, currentAssignments, overlayRules);
    }

    private void updateEntity(Entity entity, RandomSettings settings,
                              RandomAssignments<Identifier> currentAssignments, OverlayRules overlayRules) {
        if (!EntityHosts.selectable(entity) || EntityHosts.expireAI(entity)) return;
        if (overlayRules.reconcile(entity)) {
            if (isAutomatic(entity)) clearSelection(entity);
            return;
        }
        if (EntityHosts.hasOverlays(entity)) return;
        var recorded = entity.hasData(SELECTION) ? entity.getData(SELECTION) : null;
        var current = EntityHosts.current(entity);
        if ("".equals(recorded) || (recorded == null && current != null)) return;

        EntityType<?> source = null;
        if (settings.mode() != RandomMode.OFF && !(entity instanceof Mob mob && mob.isNoAi())) {
            var entityId = EntityType.getKey(entity.getType());
            var itemId = settings.splitItems() && entity instanceof ItemEntity drop
                ? BuiltInRegistries.ITEM.getKey(drop.getItem().getItem()) : null;
            var sourceId = currentAssignments.source(entityId, entity instanceof Mob, entity.getUUID(), itemId, settings);
            if (sourceId != null) source = BuiltInRegistries.ENTITY_TYPE.getOptional(sourceId).orElse(null);
        }
        if (source == null) {
            if (recorded != null) {
                EntityHosts.apply(entity, null);
                entity.removeData(SELECTION);
            }
            return;
        }

        String selected = EntityType.getKey(source).toString();
        if (selected.equals(recorded)) return;
        var replacement = source == entity.getType() ? null : source;
        if (current != replacement) EntityHosts.apply(entity, replacement);
        entity.setData(SELECTION, selected);
    }

    private static final class Rerolls extends SavedData {
        private static final Codec<Rerolls> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("count").forGetter(rerolls -> rerolls.count),
            Codec.INT.optionalFieldOf("interval_days", 0).forGetter(rerolls -> rerolls.intervalDays),
            Codec.LONG.optionalFieldOf("interval_start", 0L).forGetter(rerolls -> rerolls.intervalStart)
        ).apply(instance, Rerolls::new));
        static final SavedDataType<Rerolls> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(AISwap.MODID, "random_ai"), () -> new Rerolls(0, 0, 0), CODEC);

        private long count;
        private int intervalDays;
        private long intervalStart;

        Rerolls(long count, int intervalDays, long intervalStart) {
            this.count = count;
            this.intervalDays = intervalDays;
            this.intervalStart = intervalStart;
        }

        void startInterval(int days, long now) {
            intervalDays = days;
            intervalStart = days == 0 ? 0 : now;
            setDirty();
        }
    }
}
