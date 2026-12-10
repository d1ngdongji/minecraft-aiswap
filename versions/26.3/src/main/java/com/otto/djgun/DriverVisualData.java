package com.otto.djgun;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.illager.SpellcasterIllager;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinArmPose;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemUseAnimation;

/** Maps donor actions onto the visual capabilities of the current body. */
final class DriverVisualData {
    private static final EntityDataAccessor<Pose> POSE = accessor(Entity.class, "DATA_POSE");
    private static final EntityDataAccessor<Byte> FLAGS = accessor(Entity.class, "DATA_SHARED_FLAGS_ID");
    private static final EntityDataAccessor<Byte> LIVING_FLAGS = accessor(LivingEntity.class, "DATA_LIVING_ENTITY_FLAGS");
    private static final EntityDataAccessor<?> SLEEPING_POS = accessor(LivingEntity.class, "SLEEPING_POS_ID");
    private static final EntityDataAccessor<Byte> MOB_FLAGS = accessor(Mob.class, "DATA_MOB_FLAGS_ID");
    private static final EntityDataAccessor<Byte> FOX = accessor(Fox.class, "DATA_FLAGS_ID");
    private static final EntityDataAccessor<Byte> TAMABLE = accessor(TamableAnimal.class, "DATA_FLAGS_ID");
    private static final EntityDataAccessor<Byte> HORSE = accessor(AbstractHorse.class, "DATA_ID_FLAGS");
    private static final EntityDataAccessor<Byte> PANDA = accessor(Panda.class, "DATA_ID_FLAGS");
    private static final EntityDataAccessor<Byte> BAT = accessor(Bat.class, "DATA_ID_FLAGS");
    private static final EntityDataAccessor<Byte> BLAZE = accessor(Blaze.class, "DATA_FLAGS_ID");
    private static final EntityDataAccessor<Byte> VEX = accessor(Vex.class, "DATA_FLAGS_ID");
    private static final EntityDataAccessor<Byte> SPELL = accessor(SpellcasterIllager.class, "DATA_SPELL_CASTING_ID");
    private static final EntityDataAccessor<Boolean> GHAST = accessor(Ghast.class, "DATA_IS_CHARGING");
    private static final EntityDataAccessor<Boolean> CREEPY = accessor(Enderman.class, "DATA_CREEPY");
    private static final EntityDataAccessor<Boolean> WITCH = accessor(Witch.class, "DATA_USING_ITEM");
    private static final EntityDataAccessor<Boolean> PILLAGER = accessor(Pillager.class, "IS_CHARGING_CROSSBOW");
    private static final EntityDataAccessor<Boolean> PIGLIN_CHARGE = accessor(Piglin.class, "DATA_IS_CHARGING_CROSSBOW");
    private static final EntityDataAccessor<Boolean> PIGLIN_DANCE = accessor(Piglin.class, "DATA_IS_DANCING");
    private static final EntityDataAccessor<Boolean> DANCING = accessor(Allay.class, "DATA_DANCING");
    private static final EntityDataAccessor<Boolean> POLAR_BEAR = accessor(PolarBear.class, "DATA_STANDING_ID");
    private static final EntityDataAccessor<Boolean> CELEBRATING = accessor(Raider.class, "IS_CELEBRATING");
    private static final EntityDataAccessor<Boolean> CAMEL_DASH = accessor(Camel.class, "DASH");
    private static final EntityDataAccessor<Boolean> NAUTILUS_DASH = accessor(AbstractNautilus.class, "DASH");
    private static final EntityDataAccessor<Long> CAMEL_SIT_TIME = accessor(Camel.class, "LAST_POSE_CHANGE_TICK");

    private static final Map<EntityDataAccessor<?>, Integer> FLAG_MASKS = new IdentityHashMap<>();

    static {
        FLAG_MASKS.put(FLAGS, 154);
        FLAG_MASKS.put(LIVING_FLAGS, 4);
        FLAG_MASKS.put(MOB_FLAGS, 4);
        FLAG_MASKS.put(FOX, 37);
        FLAG_MASKS.put(TAMABLE, 1);
        FLAG_MASKS.put(HORSE, 112);
        FLAG_MASKS.put(PANDA, 8);
        FLAG_MASKS.put(BAT, 1);
        FLAG_MASKS.put(BLAZE, 1);
        FLAG_MASKS.put(VEX, 1);
    }

    private DriverVisualData() {}

    static Action classify(Mob donor) {
        Pose pose = donor.getPose();
        boolean sitting = pose == Pose.SITTING || donor instanceof Fox fox && fox.isSitting()
            || donor instanceof TamableAnimal pet && pet.isInSittingPose() || donor instanceof Panda panda && panda.isSitting()
            || donor instanceof Camel camel && camel.isCamelSitting();
        boolean sleeping = pose == Pose.SLEEPING || donor.isSleeping() || donor instanceof Bat bat && bat.isResting();
        boolean dancing = donor instanceof Allay allay && allay.isDancing() || donor instanceof Piglin piglin && piglin.isDancing()
            || donor instanceof Raider raider && raider.isCelebrating();
        boolean dashing = donor instanceof Camel camel && camel.isDashing()
            || donor instanceof AbstractNautilus nautilus && nautilus.isDashing();
        ItemUseAnimation use = donor.getUseItem().getUseAnimation();
        boolean crossbow = donor.isUsingItem() && use == ItemUseAnimation.CROSSBOW
            || donor instanceof Pillager pillager && pillager.isChargingCrossbow()
            || donor instanceof Piglin piglin && piglin.getArmPose() == PiglinArmPose.CROSSBOW_CHARGE;
        boolean standing = donor instanceof PolarBear bear && bear.isStanding()
            || donor instanceof AbstractHorse horse && horse.isStanding();
        boolean charging = crossbow || donor.isUsingItem() && switch (use) {
            case BOW, TRIDENT, SPEAR -> true;
            default -> false;
        } || switch (donor) {
            case Blaze blaze -> blaze.isOnFire();
            case Creeper creeper -> creeper.getSwellDir() > 0 || creeper.isIgnited();
            case Ghast ghast -> ghast.isCharging();
            case Guardian guardian -> guardian.hasActiveAttackTarget();
            case SpellcasterIllager caster -> caster.isCastingSpell();
            case Vex vex -> vex.isCharging();
            case WitherBoss wither -> wither.getInvulnerableTicks() > 0;
            default -> pose == Pose.INHALING || pose == Pose.SHOOTING || pose == Pose.ROARING;
        };
        boolean witchDrinking = donor instanceof Witch witch && witch.isDrinkingPotion();
        boolean drinking = witchDrinking || donor.isUsingItem() && use == ItemUseAnimation.DRINK;
        boolean eating = donor.isUsingItem() && use == ItemUseAnimation.EAT
            || donor instanceof AbstractHorse horse && horse.isEating() || donor instanceof Panda panda && panda.isEating()
            || donor instanceof Sheep sheep && sheep.getHeadEatPositionScale(0.5F) > 0.0F;
        boolean crouching = pose == Pose.CROUCHING || donor.isCrouching();
        float swelling = donor instanceof Creeper creeper ? creeper.getSwelling(1.0F) : -1.0F;
        return new Action(sitting, sleeping, dancing, dashing, standing, crossbow, charging, drinking, witchDrinking,
            eating, crouching, swelling, donor instanceof SpellcasterIllager ? donor.getEntityData().get(SPELL) : (byte) 0);
    }

    static Map<Integer, SynchedEntityData.DataValue<?>> capture(LivingEntity host, Mob donor, Action action, long sitChangedAt) {
        Map<Integer, SynchedEntityData.DataValue<?>> data = new HashMap<>();
        Pose pose = action.sleeping() ? Pose.SLEEPING : action.sitting() ? Pose.SITTING : switch (donor.getPose()) {
            case STANDING, CROUCHING, SWIMMING, FALL_FLYING, SPIN_ATTACK -> donor.getPose();
            default -> action.crouching() ? Pose.CROUCHING : Pose.STANDING;
        };
        if (host instanceof Camel) pose = action.sitting() ? Pose.SITTING : Pose.STANDING;
        if (action.sleeping() && (host instanceof Fox || host instanceof Cat || host instanceof Bat)) pose = Pose.STANDING;
        put(data, POSE, pose);
        copy(data, SLEEPING_POS, donor);
        flags(data, FLAGS, donor.getEntityData().get(FLAGS));
 
        flags(data, LIVING_FLAGS, donor.getEntityData().get(LIVING_FLAGS));
        if (host instanceof Mob) flags(data, MOB_FLAGS, donor.getEntityData().get(MOB_FLAGS));

        if (host instanceof Fox) flags(data, FOX, (action.sitting() ? 1 : 0)
            | (action.crouching() ? 4 : 0) | (action.sleeping() ? 32 : 0));
        if (host instanceof TamableAnimal) flags(data, TAMABLE, action.sitting() || action.sleeping() ? 1 : 0);
        if (host instanceof AbstractHorse) flags(data, HORSE, (action.eating() ? 80 : 0) | (action.standing() ? 32 : 0));
        if (host instanceof Panda) flags(data, PANDA, action.sitting() ? 8 : 0);
        if (host instanceof Bat) flags(data, BAT, action.sleeping() ? 1 : 0);
        if (host instanceof Blaze) flags(data, BLAZE, action.charging() ? 1 : 0);
        if (host instanceof Vex) flags(data, VEX, action.charging() ? 1 : 0);
        if (host instanceof SpellcasterIllager) put(data, SPELL, action.spell());
        if (host instanceof Ghast) put(data, GHAST, action.charging());
        if (host instanceof Enderman) put(data, CREEPY, action.charging() || donor.isAggressive());
        if (host instanceof Witch) put(data, WITCH, action.drinking());
        if (host instanceof Pillager) put(data, PILLAGER, action.crossbow());
        if (host instanceof Piglin) {
            put(data, PIGLIN_CHARGE, action.crossbow());
            put(data, PIGLIN_DANCE, action.dancing());
        }
        if (host instanceof Allay) put(data, DANCING, action.dancing());
        if (host instanceof PolarBear) put(data, POLAR_BEAR, action.standing() || action.charging());
        if (host instanceof Raider) put(data, CELEBRATING, action.dancing());
        if (host instanceof Camel) {
            put(data, CAMEL_DASH, action.dashing());
            put(data, CAMEL_SIT_TIME, action.sitting() ? -Math.max(1, sitChangedAt) : sitChangedAt);
        }
        if (host instanceof AbstractNautilus) put(data, NAUTILUS_DASH, action.dashing());
        return Map.copyOf(data);
    }

    private static <T> void copy(Map<Integer, SynchedEntityData.DataValue<?>> values, EntityDataAccessor<T> accessor, Entity donor) {
        put(values, accessor, donor.getEntityData().get(accessor));
    }

    private static <T> void put(Map<Integer, SynchedEntityData.DataValue<?>> values, EntityDataAccessor<T> accessor, T value) {
        values.put(accessor.id(), SynchedEntityData.DataValue.create(accessor, value));
    }

    private static void flags(Map<Integer, SynchedEntityData.DataValue<?>> values, EntityDataAccessor<Byte> accessor,
                              int value) {
        put(values, accessor, (byte) (value & FLAG_MASKS.get(accessor)));
    }

    @SuppressWarnings("unchecked")
    static <T> T mergeFlags(EntityDataAccessor<T> accessor, T original, T projection) {
        Integer mask = FLAG_MASKS.get(accessor);
        return mask == null ? projection : (T) Byte.valueOf((byte) (((Byte) original & ~mask) | (Byte) projection));
    }

    @SuppressWarnings("unchecked")
    private static <T> EntityDataAccessor<T> accessor(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return (EntityDataAccessor<T>) field.get(null);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Missing visual input " + owner.getSimpleName() + "." + name, ex);
        }
    }

    record Action(boolean sitting, boolean sleeping, boolean dancing, boolean dashing, boolean standing, boolean crossbow,
                  boolean charging, boolean drinking, boolean witchDrinking, boolean eating, boolean crouching,
                  float swelling, byte spell) {
        static final int SIT = 1;
        static final int SLEEP = 2;
        static final int DANCE = 4;
        static final int DASH = 8;
        static final int STAND = 16;
        static final int CHARGE = 32;
        static final int EAT = 64;
        static final int CROUCH = 128;

        int flags() {
            return (sitting ? SIT : 0) | (sleeping ? SLEEP : 0) | (dancing ? DANCE : 0) | (dashing ? DASH : 0)
                | (standing ? STAND : 0) | (charging ? CHARGE : 0) | (eating ? EAT : 0) | (crouching ? CROUCH : 0);
        }
    }
}
