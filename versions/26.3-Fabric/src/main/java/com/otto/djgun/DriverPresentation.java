package com.otto.djgun;

import io.netty.handler.codec.DecoderException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.illager.SpellcasterIllager;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import org.jspecify.annotations.Nullable;

/** Tracks visual state separately from the host's inventory and simulation. */
public final class DriverPresentation {
    private static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of(State::write, State::read);
    static final AttachmentType<State> STATE = AttachmentTypes.synchronizedData("driver_presentation", State::empty, CODEC);
    private static final ThreadLocal<Frame> RENDERING = new ThreadLocal<>();

    private DriverPresentation() {}

    static void sync(Entity host, Mob donor) {
        var action = DriverVisualData.classify(donor);
        emitCue(host, donor, action);
        if (!(host instanceof LivingEntity living)) return;
        State previous = host.hasAttached(STATE) ? host.getAttached(STATE) : State.empty();
        long now = host.level().getGameTime();
        boolean sittingChanged = previous.hasAction(State.SITTING) != action.sitting();
        long sitChangedAt = sittingChanged ? now : previous.sitChangedAt();
        var data = DriverVisualData.capture(living, donor, action, sitChangedAt);
        boolean using = donor.isUsingItem() && !donor.getUseItem().isEmpty();
        boolean drinking = action.witchDrinking() && !donor.getMainHandItem().isEmpty();
        InteractionHand hand = using ? donor.getUsedItemHand() : InteractionHand.MAIN_HAND;
        ItemStack main = donor.getMainHandItem();
        ItemStack off = donor.getOffhandItem();
        ItemStack use = using ? donor.getUseItem() : drinking ? main : ItemStack.EMPTY;
        ItemStack mainProp = hand == InteractionHand.MAIN_HAND && !use.isEmpty() ? use
            : donor.isAggressive() || CrossbowItem.isCharged(main) ? main : ItemStack.EMPTY;
        ItemStack offProp = hand == InteractionHand.OFF_HAND && !use.isEmpty() ? use
            : CrossbowItem.isCharged(off) ? off : ItemStack.EMPTY;
        long started = using ? now - donor.getTicksUsingItem()
            : drinking ? previous.useItem().isEmpty() ? now : previous.useStarted() : 0;
        int flags = action.flags();
        long changedAt = flags == previous.actions() ? previous.changedAt() : now;
        State current = new State(data, flags, host instanceof Creeper ? action.swelling() : -1.0F,
            changedAt, sitChangedAt, mainProp, offProp, use, hand, started);
        if (!current.sameAs(previous)) host.setAttached(STATE, current.copyItems());
    }

    static void emitOverlayCue(Entity host, Mob donor) {
        emitCue(host, donor, DriverVisualData.classify(donor));
    }

    private static void emitCue(Entity host, Mob donor, DriverVisualData.Action action) {
        if ((action.dancing() || action.charging()) && host.level() instanceof ServerLevel level
            && (level.getGameTime() + host.getId()) % 10 == 0) {
            emitCue(level, host, donor, action);
        }
    }

    private static void emitCue(ServerLevel level, Entity host, Mob donor, DriverVisualData.Action action) {
        ParticleOptions particle;
        if (action.dancing() && !(host instanceof Allay || host instanceof Piglin || host instanceof Raider)) {
            particle = ParticleTypes.NOTE;
        } else if (!action.charging() || donor instanceof Guardian || host instanceof Ghast || host instanceof Blaze
            || host instanceof Vex || host instanceof Creeper || host instanceof Enderman
            || host instanceof SpellcasterIllager && action.spell() != 0
            || donor.isUsingItem() && host instanceof LivingEntity) {
            return;
        } else if (donor instanceof Blaze || donor instanceof Ghast) {
            particle = ParticleTypes.SMALL_FLAME;
        } else if (donor instanceof SpellcasterIllager) {
            particle = ParticleTypes.WITCH;
        } else {
            particle = ParticleTypes.SMOKE;
        }
        level.sendParticles(particle, host.getX(), host.getY() + host.getBbHeight() * 0.85, host.getZ(),
            1, host.getBbWidth() * 0.15, 0.05, host.getBbWidth() * 0.15, 0.0);
    }

    public static @Nullable State state(Entity host) {
        return host.hasAttached(STATE) ? host.getAttached(STATE) : null;
    }

    public static void clear(Entity host) {
        if (host.hasAttached(STATE)) host.removeAttached(STATE);
    }

    public static void render(Entity entity, Runnable extraction) {
        Frame previous = RENDERING.get();
        Frame current = entity.isAlive() && entity.hasAttached(STATE) ? new Frame(entity, entity.getAttached(STATE)) : null;
        if (current == null) RENDERING.remove();
        else RENDERING.set(current);
        try {
            extraction.run();
        } finally {
            if (previous == null) RENDERING.remove();
            else RENDERING.set(previous);
        }
    }

    public static @Nullable State renderingState(Entity entity) {
        Frame frame = RENDERING.get();
        return frame != null && frame.entity() == entity ? frame.state() : null;
    }

    public static <T> T renderValue(SynchedEntityData data, EntityDataAccessor<T> accessor, T original) {
        Frame frame = RENDERING.get();
        if (frame == null || frame.entity().getEntityData() != data) return original;
        T projection = frame.state().renderValue(accessor);
        return projection == null ? original : DriverVisualData.mergeFlags(accessor, original, projection);
    }

    private record Frame(Entity entity, State state) {}

    public record State(Map<Integer, SynchedEntityData.DataValue<?>> data, int actions, float swelling, long changedAt,
                        long sitChangedAt, ItemStack mainProp,
                        ItemStack offProp, ItemStack useItem, InteractionHand usedHand, long useStarted) {
        public static final int SITTING = DriverVisualData.Action.SIT;
        public static final int SLEEPING = DriverVisualData.Action.SLEEP;
        public static final int DANCING = DriverVisualData.Action.DANCE;
        public static final int DASHING = DriverVisualData.Action.DASH;
        public static final int STANDING_UP = DriverVisualData.Action.STAND;
        public static final int CHARGING = DriverVisualData.Action.CHARGE;
        public static final int EATING = DriverVisualData.Action.EAT;
        public static final int CROUCHING = DriverVisualData.Action.CROUCH;

        public boolean hasAction(int action) {
            return (actions & action) == action;
        }

        private static State empty() {
            return new State(Map.of(), 0, -1.0F, 0, 0, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, InteractionHand.MAIN_HAND, 0);
        }

        private State copyItems() {
            return new State(data, actions, swelling, changedAt, sitChangedAt, mainProp.copy(), offProp.copy(), useItem.copy(), usedHand, useStarted);
        }

        private boolean sameAs(State other) {
            return actions == other.actions && swelling == other.swelling && changedAt == other.changedAt
                && sitChangedAt == other.sitChangedAt && useStarted == other.useStarted && usedHand == other.usedHand
                && data.equals(other.data) && ItemStack.matches(mainProp, other.mainProp)
                && ItemStack.matches(offProp, other.offProp) && ItemStack.matches(useItem, other.useItem);
        }

        @SuppressWarnings("unchecked")
        <T> @Nullable T renderValue(EntityDataAccessor<T> accessor) {
            var value = data.get(accessor.id());
            return value != null && value.serializer() == accessor.serializer() ? (T) value.value() : null;
        }

        public ItemStack prop(EquipmentSlot slot) {
            return switch (slot) {
                case MAINHAND -> mainProp;
                case OFFHAND -> offProp;
                default -> ItemStack.EMPTY;
            };
        }

        public int useTicks(Entity entity) {
            return (int) Math.clamp(entity.level().getGameTime() - useStarted, 0, Integer.MAX_VALUE);
        }

        private static void write(RegistryFriendlyByteBuf output, State state) {
            output.writeVarInt(state.data.size());
            for (var value : state.data.values()) value.write(output);
            output.writeByte(state.actions);
            output.writeFloat(state.swelling);
            output.writeVarLong(state.changedAt);
            output.writeVarLong(state.sitChangedAt);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(output, state.mainProp);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(output, state.offProp);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(output, state.useItem);
            output.writeBoolean(state.usedHand == InteractionHand.OFF_HAND);
            output.writeVarLong(state.useStarted);
        }

        private static State read(RegistryFriendlyByteBuf input) {
            int count = input.readVarInt();
            if (count < 0 || count > 255) throw new DecoderException("Invalid visual entity data count: " + count);
            Map<Integer, SynchedEntityData.DataValue<?>> data = new HashMap<>();
            for (int i = 0; i < count; i++) {
                int id = input.readUnsignedByte();
                data.put(id, SynchedEntityData.DataValue.read(input, id));
            }
            int actions = input.readUnsignedByte();
            float swelling = input.readFloat();
            long changedAt = input.readVarLong();
            long sitChangedAt = input.readVarLong();
            ItemStack main = ItemStack.OPTIONAL_STREAM_CODEC.decode(input);
            ItemStack off = ItemStack.OPTIONAL_STREAM_CODEC.decode(input);
            ItemStack use = ItemStack.OPTIONAL_STREAM_CODEC.decode(input);
            InteractionHand hand = input.readBoolean() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            return new State(Map.copyOf(data), actions, swelling, changedAt, sitChangedAt, main, off, use, hand, input.readVarLong());
        }
    }
}
