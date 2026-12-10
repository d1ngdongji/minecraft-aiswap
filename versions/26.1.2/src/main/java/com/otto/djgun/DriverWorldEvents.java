package com.otto.djgun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.squid.Squid;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class DriverWorldEvents {
    private DriverWorldEvents() {}

    public static void entityEvent(ServerLevel level, Entity donor, Entity host, byte event) {
        if (event == EntityEvent.START_ATTACKING) {
            DriverCombat.attackStarted(donor);
            return;
        }
        if (event == EntityEvent.SQUID_ANIM_SYNCH && donor instanceof Squid && host instanceof Squid) {
            level.broadcastEntityEvent(host, event);
            return;
        }

        switch (event) {
            case EntityEvent.TAMING_SUCCEEDED, EntityEvent.LOVE_HEARTS, EntityEvent.IN_LOVE_HEARTS,
                EntityEvent.TRUSTING_SUCCEEDED -> particles(level, host, ParticleTypes.HEART, 7);
            case EntityEvent.TAMING_FAILED, EntityEvent.TRUSTING_FAILED -> particles(level, host, ParticleTypes.SMOKE, 7);
            case EntityEvent.VILLAGER_ANGRY -> particles(level, host, ParticleTypes.ANGRY_VILLAGER, 5);
            case EntityEvent.VILLAGER_HAPPY, EntityEvent.DOLPHIN_LOOKING_FOR_TREASURE ->
                particles(level, host, ParticleTypes.HAPPY_VILLAGER, 7);
            case EntityEvent.VILLAGER_SWEAT, EntityEvent.SHAKE_WETNESS, EntityEvent.DROWN_PARTICLES ->
                particles(level, host, ParticleTypes.SPLASH, 8);
            case EntityEvent.WITCH_HAT_MAGIC -> particles(level, host, ParticleTypes.WITCH, 12);
            case EntityEvent.SILVERFISH_MERGE_ANIM, EntityEvent.POOF -> particles(level, host, ParticleTypes.POOF, 12);
            case EntityEvent.RAVAGER_ROARED -> particles(level, host, ParticleTypes.POOF, 40);
            case EntityEvent.RAVAGER_STUNNED -> particles(level, host, ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0.498F, 0.514F, 0.573F), 8);
            case EntityEvent.TELEPORT -> particles(level, host, ParticleTypes.PORTAL, 24);
            case EntityEvent.PROTECTED_FROM_DEATH -> {
                particles(level, host, ParticleTypes.TOTEM_OF_UNDYING, 30);
                sound(level, donor, host, SoundEvents.TOTEM_USE);
            }
            case EntityEvent.GUARDIAN_ATTACK_SOUND -> sound(level, donor, host, SoundEvents.GUARDIAN_ATTACK);
            case EntityEvent.SNIFFER_DIGGING_SOUND -> {
                groundParticles(level, host, donor.position().add(donor.getLookAngle().scale(1.5)));
                sound(level, donor, host, SoundEvents.SNIFFER_DIGGING);
            }
            case EntityEvent.ARMADILLO_PEEK -> sound(level, donor, host, SoundEvents.ARMADILLO_PEEK);
            case EntityEvent.OFFER_FLOWER -> flower(level, donor, host);
            case EntityEvent.EAT_GRASS, EntityEvent.JUMP -> groundParticles(level, host, host.position());
            case EntityEvent.START_RAM -> {
                // The preparation sends this on every tick. END_RAM also covers cancellation.
                if (donor.tickCount % 5 == 0) {
                    groundParticles(level, host, host.position().add(donor.getLookAngle().scale(0.55)));
                }
            }
            case EntityEvent.TENDRILS_SHIVER -> particles(level, host, ParticleTypes.SCULK_SOUL, 6);
            case EntityEvent.SONIC_CHARGE -> particles(level, host, ParticleTypes.SCULK_CHARGE_POP, 8);
            case EntityEvent.SHAKE -> particles(level, host, ParticleTypes.CRIT, 6);
            case EntityEvent.FOX_EAT -> {
                if (donor instanceof LivingEntity living) itemParticles(level, host, living.getMainHandItem());
            }
            default -> {
                // The other bytes control native entity state or require a matching model.
            }
        }
    }

    public static void flower(ServerLevel level, Entity donor, Entity host) {
        Vec3 direction = Vec3.directionFromRotation(0.0F, donor.getYHeadRot());
        Vec3 position = host.position().add(direction.scale(Math.max(0.4, host.getBbWidth() * 0.55)));
        ItemParticleOption poppy = new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.POPPY)));
        level.sendParticles(poppy, position.x, position.y + Math.max(0.18, host.getBbHeight() * 0.65), position.z,
            4, 0.08, 0.08, 0.08, 0.02);
    }

    public static void brokenItem(ServerLevel level, LivingEntity donor, Entity host, ItemStack stack) {
        Holder<SoundEvent> breakSound = stack.get(DataComponents.BREAK_SOUND);
        if (breakSound != null && !donor.isSilent() && !host.isSilent()) {
            level.playSound(null, host.getX(), host.getY(), host.getZ(), breakSound, donor.getSoundSource(), 0.8F,
                0.8F + donor.getRandom().nextFloat() * 0.4F);
        }
        itemParticles(level, host, stack);
    }

    private static void itemParticles(ServerLevel level, Entity host, ItemStack stack) {
        if (!stack.isEmpty()) {
            particles(level, host, new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(stack)), 8);
        }
    }

    private static void particles(ServerLevel level, Entity host, ParticleOptions particle, int count) {
        double width = Math.max(0.18, host.getBbWidth() * 0.4);
        double height = Math.max(0.18, host.getBbHeight() * 0.3);
        level.sendParticles(particle, host.getX(), host.getY() + height * 2, host.getZ(), count, width, height, width, 0.04);
    }

    private static void groundParticles(ServerLevel level, Entity host, Vec3 position) {
        BlockPos below = BlockPos.containing(position.x, host.getY() - 0.1, position.z);
        BlockState state = level.getBlockState(below);
        if (state.getRenderShape() != RenderShape.INVISIBLE) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), position.x, host.getY() + 0.1,
                position.z, 15, 0.25, 0.15, 0.25, 0.06);
        }
    }

    private static void sound(ServerLevel level, Entity donor, Entity host, SoundEvent sound) {
        if (!donor.isSilent() && !host.isSilent()) {
            level.playSound(null, host.getX(), host.getY(), host.getZ(), sound, donor.getSoundSource(), 1.0F, 1.0F);
        }
    }
}
