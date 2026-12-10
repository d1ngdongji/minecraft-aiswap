package com.otto.djgun;

import com.otto.djgun.mixin.SynchedDataItems;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

/** The source's native tracked state, independent of the host's entity-data layout. */
public record DriverBoneState(EntityType<?> source, int generation, long changedAt,
                              List<SynchedEntityData.DataValue<?>> data, List<Cue> cues) {
    public static final int CUE_LIFETIME = 40;
    static final int MAX_CUES = 16;
    private static final StreamCodec<RegistryFriendlyByteBuf, DriverBoneState> CODEC =
        StreamCodec.of(DriverBoneState::write, DriverBoneState::read);
    public static final AttachmentType<DriverBoneState> STATE = AttachmentTypes.synchronizedData("driver_bones",
        () -> new DriverBoneState(EntityTypes.PIG, 0, 0, List.of(), List.of()), CODEC);

    static void sync(Entity host, Mob source, List<Cue> pending) {
        var items = ((SynchedDataItems) source.getEntityData()).aiswap$items();
        DriverBoneState previous = host.hasAttached(STATE) ? host.getAttached(STATE) : null;
        long now = host.level().getGameTime();
        List<Cue> cues = previous != null && previous.generation == source.getId() ? previous.cues : List.of();
        if (!pending.isEmpty() || (!cues.isEmpty() && now - cues.getFirst().at() >= CUE_LIFETIME)) {
            var recent = new ArrayList<Cue>(MAX_CUES);
            for (Cue cue : cues) {
                if (now - cue.at() < CUE_LIFETIME) recent.add(cue);
            }
            recent.addAll(pending);
            cues = List.copyOf(recent.subList(Math.max(0, recent.size() - MAX_CUES), recent.size()));
        }
        if (previous != null && previous.generation == source.getId() && previous.cues.equals(cues)
            && sameData(items, previous.data)) return;

        var values = Arrays.stream(items).<SynchedEntityData.DataValue<?>>map(SynchedEntityData.DataItem::value).toList();
        host.setAttached(STATE, new DriverBoneState(source.getType(), source.getId(), now, values, cues));
    }

    private static boolean sameData(SynchedEntityData.DataItem<?>[] items, List<SynchedEntityData.DataValue<?>> previous) {
        if (items.length != previous.size()) return false;
        for (int i = 0; i < items.length; i++) {
            if (!sameValue(items[i].getValue(), previous.get(i).value())) return false;
        }
        return true;
    }

    public static boolean sameValue(Object first, Object second) {
        if (first instanceof ItemStack a && second instanceof ItemStack b) return ItemStack.matches(a, b);
        return Objects.equals(first, second);
    }

    static boolean isAnimationCue(byte event) {
        return event == EntityEvent.START_ATTACKING || event == EntityEvent.STOP_ATTACKING || event == EntityEvent.SONIC_CHARGE;
    }

    public static void clear(Entity host) {
        if (host.hasAttached(STATE)) host.removeAttached(STATE);
    }

    public record Cue(int sequence, long at, byte event) {}

    private static void write(RegistryFriendlyByteBuf output, DriverBoneState state) {
        EntityType.STREAM_CODEC.encode(output, state.source);
        output.writeVarInt(state.generation);
        output.writeVarLong(state.changedAt);
        output.writeVarInt(state.data.size());
        for (var value : state.data) value.write(output);
        output.writeVarInt(state.cues.size());
        for (Cue cue : state.cues) {
            output.writeVarInt(cue.sequence());
            output.writeVarLong(cue.at());
            output.writeByte(cue.event());
        }
    }

    private static DriverBoneState read(RegistryFriendlyByteBuf input) {
        var source = EntityType.STREAM_CODEC.decode(input);
        int generation = input.readVarInt();
        long changedAt = input.readVarLong();
        int size = input.readVarInt();
        if (size < 0 || size > 255) throw new DecoderException("Invalid AI source data size: " + size);
        List<SynchedEntityData.DataValue<?>> values = new ArrayList<>(size);
        for (int i = 0; i < size; i++) values.add(SynchedEntityData.DataValue.read(input, input.readUnsignedByte()));
        int cueCount = input.readVarInt();
        if (cueCount < 0 || cueCount > MAX_CUES) throw new DecoderException("Invalid AI animation cue count: " + cueCount);
        List<Cue> cues = new ArrayList<>(cueCount);
        for (int i = 0; i < cueCount; i++) cues.add(new Cue(input.readVarInt(), input.readVarLong(), input.readByte()));
        return new DriverBoneState(source, generation, changedAt, List.copyOf(values), List.copyOf(cues));
    }

}
