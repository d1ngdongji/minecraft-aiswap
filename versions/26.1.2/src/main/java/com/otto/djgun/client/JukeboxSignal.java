package com.otto.djgun.client;

import com.otto.djgun.mixin.ClientLevelEvents;
import com.otto.djgun.mixin.JukeboxSongsPlaying;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Supplies the vanilla nearby-record signal to an entity used only for render sampling. */
final class JukeboxSignal {
    // The same range a vanilla parrot keeps dancing within.
    private static final double DANCE_RANGE = 3.46;
    private @Nullable BlockPos playing;

    void update(LivingEntity source, ClientLevel level) {
        var handler = ((ClientLevelEvents) level).aiswap$levelEventHandler();
        var songs = ((JukeboxSongsPlaying) (Object) handler).aiswap$playingJukeboxSongs();
        var nearby = findNearby(songs.keySet(), source.position(), pos -> {
            var state = level.getBlockState(pos);
            return state.is(Blocks.JUKEBOX) && state.getValue(JukeboxBlock.HAS_RECORD);
        });
        if (Objects.equals(playing, nearby)) return;

        if (playing != null) source.setRecordPlayingNearby(playing, false);
        if (nearby != null) source.setRecordPlayingNearby(nearby, true);
        playing = nearby;
    }

    static @Nullable BlockPos findNearby(Iterable<BlockPos> playing, Vec3 position, Predicate<BlockPos> hasRecord) {
        double nearestDistance = DANCE_RANGE * DANCE_RANGE;
        BlockPos nearest = null;
        for (BlockPos jukebox : playing) {
            double distance = jukebox.distToCenterSqr(position);
            if (distance < nearestDistance && hasRecord.test(jukebox)) {
                nearestDistance = distance;
                nearest = jukebox;
            }
        }
        return nearest;
    }
}
