package com.otto.djgun;

import com.otto.djgun.mixin.DriverEquipment;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.fish.Pufferfish;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.monster.warden.WardenAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.GameEventListenerRegistry;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

/** Runs type-bound vanilla behavior on its own body, using the real mob as its position in the world. */
public final class MobDriver implements BehaviorDriver {
    private static final ThreadLocal<MobDriver> ACTIVE = new ThreadLocal<>();
    private static final java.util.Map<Entity, MobDriver> LIVE =
        java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** Diagnostic: donor state for the given host, or null when no driver is live. */
    static String donorState(Entity host) {
        MobDriver driver = LIVE.get(host);
        if (driver == null || driver.closed) return "no live driver";
        Mob donor = driver.donor;
        return "donor=" + EntityType.getKey(donor.getType()) + " pos=" + donor.position()
            + " noAi=" + donor.isNoAi() + " pathing=" + !donor.getNavigation().isDone()
            + " onGround=" + donor.onGround() + " dy=" + donor.getDeltaMovement().y;
    }

    private final Entity host;
    private final Identifier overlayId;
    private final Mob donor;
    private final GameRules rules;
    private final List<Item> interactionFood;
    private final List<DriverBoneState.Cue> pendingBoneCues = new ArrayList<>();
    private final List<BorrowedListener> listeners = new ArrayList<>();
    private final ArrayDeque<HostHit> pendingHits = new ArrayDeque<>();
    private DamageSource relayedHit;
    private DamageSource lastHostHit;
    private long lastHostHitTime;
    private LivingEntity pendingTarget;
    private LivingEntity observedBrainTarget;
    private boolean targetChanged;
    private boolean projectingTarget;
    private boolean closeLeash;
    private boolean farLeash;
    private boolean hadLeash;
    private boolean mirroredOwner;
    private boolean mirroredLove;
    private boolean closed;
    private double blockedDescent;
    private int cueSequence;
    private int hurtTimestamp = -1;
    private int lastAttackTimestamp = -1;

    /** Resolves the untracked source only while its own driver is running. */
    public static Entity hostFor(Entity source) {
        MobDriver driver = ACTIVE.get();
        return driver != null && driver.donor == source ? driver.host : null;
    }

    static String activeDiagnostic() {
        MobDriver driver = ACTIVE.get();
        if (driver == null) return null;
        return "borrowed=" + EntityType.getKey(driver.donor.getType())
            + " host=" + EntityType.getKey(driver.host.getType()) + "#" + driver.host.getId()
            + " hostPos=" + driver.host.blockPosition().toShortString();
    }

    public static boolean captureFallCollision(Entity source, double blockedDescent) {
        MobDriver driver = ACTIVE.get();
        if (driver == null || driver.donor != source) return false;
        driver.blockedDescent = blockedDescent;
        return true;
    }

    public static boolean mutesAmbientSounds(Entity source) {
        MobDriver driver = ACTIVE.get();
        return driver != null && driver.donor == source && AISwapRules.muteAiAmbientSounds(driver.rules);
    }

    public static double minimumAttackDamage(Entity source) {
        MobDriver driver = ACTIVE.get();
        return driver != null && driver.donor == source ? AISwapRules.minimumAttackDamage(driver.rules) : 0.0;
    }

    public static boolean isRelayingHit(Entity source, DamageSource hit) {
        MobDriver driver = ACTIVE.get();
        return driver != null && driver.donor == source && driver.relayedHit == hit;
    }

    public static boolean usesHostLove(Animal source) {
        MobDriver driver = ACTIVE.get();
        return driver != null && driver.donor == source && driver.mirroredLove;
    }

    public static DamageSource lastHostHit(Entity source, int timeout) {
        MobDriver driver = ACTIVE.get();
        return driver != null && driver.donor == source && source.level().getGameTime() - driver.lastHostHitTime <= timeout
            ? driver.lastHostHit : null;
    }

    public static void captureAnimationCue(Entity source, byte event) {
        MobDriver driver = ACTIVE.get();
        if (driver == null || driver.donor != source || !(driver.host instanceof LivingEntity)
            || !driver.redirectsBones() || !DriverBoneState.isAnimationCue(event)) return;

        if (driver.pendingBoneCues.size() == DriverBoneState.MAX_CUES) driver.pendingBoneCues.removeFirst();
        driver.pendingBoneCues.add(new DriverBoneState.Cue(++driver.cueSequence, source.level().getGameTime(), event));
    }

    private boolean redirectsBones() {
        return rules.get(AISwapRules.animationRedirect());
    }

    public MobDriver(Entity host, EntityType<?> type, ServerLevel level) {
        this(host, type, level, null);
    }

    MobDriver(Entity host, EntityType<?> type, ServerLevel level, Identifier overlayId) {
        this.overlayId = overlayId;
        this.host = host;
        rules = level.getGameRules();
        donor = MobCatalog.create(type, level);
        if (donor == null) throw new IllegalArgumentException("Not a mob: " + EntityType.getKey(type));
        interactionFood = MobCatalog.foodItems(donor, level);
        if (donor instanceof Slime slime) slime.setSize(host instanceof Slime body ? body.getSize() : 2, true);
        donor.snapTo(host.position(), host.getYRot(), host.getXRot());
        donor.setPersistenceRequired();
        donor.setInvulnerable(true);
        if (donor instanceof Warden warden) {
            // The source skips finalizeSpawn. Vanilla only refreshes a dig cooldown that already exists.
            warden.getBrain().setMemoryWithExpiry(MemoryModuleType.DIG_COOLDOWN, Unit.INSTANCE, WardenAi.DIGGING_COOLDOWN);
        } else if (donor instanceof AbstractPiglin piglin) {
            piglin.setImmuneToZombification(true);
        } else if (donor instanceof Hoglin hoglin) {
            hoglin.setImmuneToZombification(true);
        }
        ((DriverEquipment) donor).aiswap$equip(donor.getRandom(), level.getCurrentDifficultyAt(host.blockPosition()));
        donor.setCanPickUpLoot(false);
        if (overlayId == null) LIVE.put(host, this);
        HostInteractionState.load(host, donor, overlayId);
        donor.updateDynamicGameEventListener((listener, world) -> listeners.add(new BorrowedListener(listener.getListener())));
    }

    private final class BorrowedListener implements GameEventListener {
        private final GameEventListener listener;
        private SectionPos section;
        private GameEventListenerRegistry registry;

        private BorrowedListener(GameEventListener listener) {
            this.listener = listener;
        }

        @Override public PositionSource getListenerSource() { return listener.getListenerSource(); }
        @Override public int getListenerRadius() { return listener.getListenerRadius(); }
        @Override public DeliveryMode getDeliveryMode() { return listener.getDeliveryMode(); }

        @Override
        public boolean handleGameEvent(ServerLevel level, Holder<GameEvent> event, GameEvent.Context context, Vec3 position) {
            return !closed && host.isAlive() && donor.isAlive() && context.sourceEntity() != host
                && withSource(() -> listener.handleGameEvent(level, event, context, position));
        }

        private void move(ServerLevel level) {
            var current = getListenerSource().getPosition(level).map(SectionPos::of).orElse(null);
            if (current != null && current.equals(section)) return;
            remove();
            if (current == null) return;

            var chunk = level.getChunkSource().getChunkNow(current.x(), current.z());
            if (chunk == null) return;
            registry = chunk.getListenerRegistry(current.y());
            registry.register(this);
            section = current;
        }

        private void remove() {
            if (registry == null) return;
            // Tracking can end inside ChunkHolder.updateFutures, where a chunk lookup can re-enter distance updates.
            registry.unregister(this);
            registry = null;
            section = null;
        }
    }

    private <T> T withSource(Supplier<T> action) {
        MobDriver previous = ACTIVE.get();
        ACTIVE.set(this);
        try {
            return action.get();
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    void hostHurt(DamageSource source, float damage) {
        pendingHits.addLast(new HostHit(source, damage));
        lastHostHit = source;
        lastHostHitTime = host.level().getGameTime();
    }

    void hostTargetChanged(LivingEntity target) {
        if (projectingTarget) return;
        pendingTarget = target;
        targetChanged = true;
    }

    void hostLeashMovement(boolean close) {
        closeLeash = close;
        farLeash = !close;
    }

    private LivingEntity hostBrainTarget() {
        if (!(host instanceof Mob body)) return null;
        var memory = body.getBrain().getMemoryInternal(MemoryModuleType.ATTACK_TARGET);
        return memory != null ? memory.orElse(null) : null;
    }

    boolean playerTouch(Player player) {
        if (!(donor instanceof Slime || donor instanceof Pufferfish)) return false;
        donor.setPos(host.position());
        return withSource(() -> {
            donor.playerTouch(player);
            DriverCombat.flush(donor);
            return true;
        });
    }

    InteractionResult interact(Player player, InteractionHand hand) {
        donor.setPos(host.position());
        return withSource(() -> {
            syncHostInteractionState();
            LivingEntity body = host instanceof LivingEntity living ? living : null;
            if (body != null) {
                donor.setHealth(body.getHealth());
                if (donor.isBaby() != body.isBaby()) donor.setBaby(body.isBaby());
            }
            InteractionResult result = ((TestSubject) donor).aiswap$interact(player, hand);
            if (result.consumesAction()) {
                if (body != null) {
                    if (donor.getHealth() > body.getHealth()) body.setHealth(donor.getHealth());
                    if (mirroredLove && donor instanceof Animal animal && body instanceof Animal hostAnimal) {
                        hostAnimal.setInLoveTime(animal.getInLoveTime());
                    }
                }
                finishHostInteractionState();
                host.gameEvent(GameEvent.ENTITY_INTERACT, player);
            }
            HostInteractionState.save(host, donor, mirroredOwner, overlayId);
            if (overlayId == null) HostInteractionOffer.sync(host, donor, interactionFood);
            if (result instanceof InteractionResult.Success success
                && success.swingSource() == InteractionResult.SUCCESS.swingSource()) {
                return new InteractionResult.Success(InteractionResult.SUCCESS_SERVER.swingSource(), success.itemContext());
            }
            return result;
        });
    }

    private void syncHostInteractionState() {
        if (host instanceof TamableAnimal body && donor instanceof TamableAnimal pet) {
            if (body.isTame() || mirroredOwner) {
                if (pet.isTame() != body.isTame()) pet.setTame(body.isTame(), true);
                pet.setOwnerReference(body.getOwnerReference());
                pet.setOrderedToSit(body.isOrderedToSit());
                mirroredOwner = body.isTame();
            }
        }
        if (host instanceof Animal body && donor instanceof Animal animal) {
            if (body.isInLove() || mirroredLove) animal.setInLoveTime(body.getInLoveTime());
            mirroredLove = body.isInLove();
        }
    }

    private void finishHostInteractionState() {
        if (mirroredLove && host instanceof Animal body && donor instanceof Animal animal && !animal.isInLove()) {
            body.resetLove();
            if (animal.getAge() > 0) body.setAge(animal.getAge());
        }
        if (mirroredOwner && host instanceof TamableAnimal body && donor instanceof TamableAnimal pet) {
            body.setOrderedToSit(pet.isOrderedToSit());
        }
    }

    LivingEntity attackTarget() {
        return withSource(() -> OverlayTargets.attackTarget(host, donor));
    }

    void synchronizeAttackTarget(LivingEntity target) {
        withSource(() -> {
            OverlayTargets.synchronize(donor, target);
            return null;
        });
    }

    void followAttackTarget(LivingEntity target, Runnable tick) {
        withSource(() -> {
            pendingTarget = null;
            targetChanged = false;
            OverlayTargets.follow(donor, target, tick);
            return null;
        });
    }

    private void applyHostEvents(ServerLevel level) {
        if (overlayId == null || !EntityHosts.keepsNativeAi(host) && !OverlayTargets.configured(host)) {
            LivingEntity brainTarget = hostBrainTarget();
            if (!targetChanged && brainTarget != observedBrainTarget) hostTargetChanged(brainTarget);
            observedBrainTarget = brainTarget;
        }
        if (targetChanged) {
            LivingEntity target = pendingTarget;
            targetChanged = false;
            pendingTarget = null;
            if (target == host || target != null && (target.level() != level || !target.isAlive())) target = null;
            donor.setTarget(target);
            if (donor.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
                donor.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, donor.getTargetUnchecked());
            }
        }
        Entity holder = host instanceof Leashable leashable ? leashable.getLeashHolder() : null;
        if (holder != null && holder.level() == level) {
            if (donor instanceof PathfinderMob) donor.setHomeTo(holder.blockPosition(), (int) donor.leashElasticDistance() - 1);
            if (closeLeash) donor.closeRangeLeashBehaviour(holder);
            if (farLeash) {
                donor.getNavigation().stop();
                donor.leashTooFarBehaviour();
            }
            hadLeash = true;
        } else if (hadLeash) {
            donor.onLeashRemoved();
            hadLeash = false;
        }
        closeLeash = false;
        farLeash = false;
        for (int remaining = pendingHits.size(); remaining > 0; remaining--) {
            HostHit hit = pendingHits.removeFirst();
            if (!(host instanceof LivingEntity) && !hit.source().is(DamageTypeTags.NO_ANGER)
                && hit.source().getEntity() instanceof LivingEntity attacker) {
                donor.setLastHurtByMob(attacker);
            }
            relayedHit = hit.source();
            try {
                donor.hurtServer(level, hit.source(), hit.damage());
            } finally {
                relayedHit = null;
            }
        }
    }

    public void tick() {
        tick(null, null);
    }

    @Override
    public void tickOverlay(OverlayMotion motion, OverlaySource settings) {
        tick(motion, settings);
    }

    private void tick(OverlayMotion motion, OverlaySource settings) {
        ServerLevel level = (ServerLevel) host.level();
        Vec3 start = motion == null ? host.position() : motion.startPosition;
        donor.setPos(start);
        for (var listener : listeners) listener.move(level);
        boolean projectileSteeringOnly = BehaviorDriver.projectileSteeringOnly(host);
        if (!projectileSteeringOnly && (host instanceof Mob || donor.tickCount == 0)) {
            donor.setDeltaMovement(motion == null ? host.getDeltaMovement() : motion.startVelocity);
        }
        double donorVerticalSpeed = donor.getDeltaMovement().y;
        donor.setOnGround(motion == null ? host.onGround() : motion.startOnGround);
        blockedDescent = 0.0;
        donor.setTicksFrozen(host.getTicksFrozen());
        donor.setAirSupply(host.getAirSupply());
        donor.isInPowderSnow = host.isInPowderSnow;
        if (host instanceof LivingEntity living && hurtTimestamp != living.getLastHurtByMobTimestamp()) {
            donor.setLastHurtByMob(living.getLastHurtByMob());
            hurtTimestamp = living.getLastHurtByMobTimestamp();
        }

        withSource(() -> {
            if (host instanceof LivingEntity living) {
                if (donor.isBaby() != living.isBaby()) donor.setBaby(living.isBaby());
                donor.setHealth(living.getHealth());
                donor.setAbsorptionAmount(living.getAbsorptionAmount());
            }
            syncHostInteractionState();
            applyHostEvents(level);
            // The donor is persistence-required, so Mob.checkDespawn never resets noActionTime.
            donor.setNoActionTime(0);
            donor.tick();
            if (closed || !host.isAlive()) return null;
            DriverCombat.flush(donor);
            finishHostInteractionState();
            HostInteractionState.save(host, donor, mirroredOwner, overlayId);
            if (overlayId == null) HostInteractionOffer.sync(host, donor, interactionFood);
            return null;
        });
        if (closed || !host.isAlive()) return;
        if (donor.isRemoved()) throw new IllegalStateException("AI source removed itself: " + donor.getRemovalReason());
        boolean playerControlled = host.getControllingPassenger() instanceof Player;
        if (!playerControlled && !host.isPassenger()) {
            Vec3 movement = donor.position().subtract(start);
            if (projectileSteeringOnly && donor.getGravity() > 0 && movement.y < 0
                && Math.abs(movement.y - donorVerticalSpeed) < 1.0E-5) {
                // A falling donor carried over its vertical speed without steering down this tick.
                movement = movement.horizontal();
            }
            if (host instanceof LivingEntity && blockedDescent > 0.0) {
                // Replay the blocked part of the descent so the host detects its own landing.
                movement = movement.add(0.0, -blockedDescent, 0.0);
            }
            if (settings != null) {
                if (settings.movement()) motion.move(movement, donor.getDeltaMovement());
            } else {
                boolean gliding = BehaviorDriver.move(host, movement, projectileSteeringOnly);
                if (!gliding && !(host instanceof Projectile)) {
                    host.setDeltaMovement(donor.getDeltaMovement());
                    if (!(host instanceof LivingEntity)) host.setOnGround(donor.onGround());
                }
            }
        }
        if (settings != null) {
            if (!playerControlled && !projectileSteeringOnly && settings.facing()) {
                motion.face(donor.getYRot(), donor.getXRot(), donor.getYHeadRot(), donor.yBodyRot);
            }
            if (donor.isAggressive()) motion.markAggressive();
            DriverPresentation.emitOverlayCue(host, donor);
            DriverBeam.sync(host, donor);
            pendingBoneCues.clear();
            if (!EntityHosts.keepsNativeAi(host)) syncLastAttack();
            return;
        }
        if (!playerControlled && !projectileSteeringOnly) {
            host.setYRot(donor.getYRot());
            host.setXRot(donor.getXRot());
            host.setYHeadRot(donor.getYHeadRot());
            host.setYBodyRot(donor.yBodyRot);
        }
        if (!listeners.isEmpty()) {
            donor.setPos(host.position());
            for (var listener : listeners) listener.move(level);
        }
        DriverPresentation.sync(host, donor);
        DriverBeam.sync(host, donor);
        if (host instanceof LivingEntity && redirectsBones()) {
            DriverBoneState.sync(host, donor, pendingBoneCues);
        } else {
            DriverBoneState.clear(host);
        }
        pendingBoneCues.clear();
        syncLastAttack();
        if (!(host instanceof Mob body)) {
            if (!(host instanceof Projectile)) host.setDeltaMovement(Vec3.ZERO);
            return;
        }
        body.setAggressive(donor.isAggressive());
        if (!targetChanged && body.getTarget() != donor.getTarget()) {
            projectingTarget = true;
            try {
                body.setTarget(donor.getTarget());
            } finally {
                projectingTarget = false;
            }
        }
    }

    private void syncLastAttack() {
        if (host instanceof LivingEntity living && donor.getLastHurtMob() != null
            && donor.getLastHurtMobTimestamp() != lastAttackTimestamp) {
            living.setLastHurtMob(donor.getLastHurtMob());
            lastAttackTimestamp = donor.getLastHurtMobTimestamp();
        }
    }

    // Exclude the body itself from the donor's spatial queries (sensors, attacks and collisions).
    public static <T extends Entity> Predicate<T> excludeHost(Predicate<T> original) {
        MobDriver active = ACTIVE.get();
        if (active == null) return original;
        return e -> e != active.host && !(e instanceof PartEntity<?> part && part.getParent() == active.host)
            && original.test(e);
    }

    static void entityJoining(EntityJoinLevelEvent event) {
        MobDriver active = ACTIVE.get();
        if (active == null) return;
        if (event.getEntity() == active.donor) event.setCanceled(true);
        if (!event.isCanceled() && event.getEntity() instanceof Projectile shot && shot.getOwner() == active.donor) {
            shot.setOwner(active.host);
            DriverCombat.projectileReleased(active.donor);
        }
        if (!event.isCanceled() && !event.loadedFromDisk() && event.getEntity() != active.host) {
            EntityHosts.preventSpawnLoop(active.host, event.getEntity());
        }
    }

    static void entityLeaving(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy()) {
            HostInteractionState.release(entity);
            HostInteractionState.releaseOverlays(entity);
        }
        if (entity instanceof TestSubject subject) subject.aiswap$releaseDriver();
        EntityHosts.release(entity);
    }

    public static void clearAnimation(Entity host) {
        DriverExplosionAnimation.syncFuse(host, 0.0F);
        HostInteractionOffer.clear(host);
        DriverBoneState.clear(host);
        DriverBeam.clear(host);
        DriverPresentation.clear(host);
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (overlayId == null) LIVE.remove(host);
        if (overlayId == null) clearAnimation(host);
        else {
            if (donor instanceof net.minecraft.world.entity.monster.Creeper) DriverExplosionAnimation.syncFuse(host, 0.0F);
            if (donor instanceof net.minecraft.world.entity.monster.Guardian) DriverBeam.clear(host);
        }
        for (var listener : listeners) listener.remove();
        if (!ChunkUpdateCleanup.defer(this)) disposeDonor();
    }

    @SuppressWarnings("unchecked")
    void disposeDonor() {
        var level = (ServerLevel) donor.level();
        try {
            // Behaviors can query blocks in stop(), including the sniffer's dig-site search.
            if (!level.getServer().isStopped()) ((Brain<Mob>) donor.getBrain()).stopAll(level, donor);
        } finally {
            donor.getNavigation().stop();
            donor.stopRiding();
            donor.ejectPassengers();
            donor.discard();
        }
    }

    private record HostHit(DamageSource source, float damage) {}
}
