package com.wemmbudweller.entity.berserk;

import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.ability.BerserkHold;
import com.wemmbudweller.entity.ability.BlockBreaker;
import com.wemmbudweller.entity.ability.ShieldStun;
import com.wemmbudweller.entity.ai.DwellerBrain;
import com.wemmbudweller.registry.ModSounds;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Server side of Berserker Fury Mode, owned by the {@link DwellerBrain}. Everything that matters is decided here and nowhere else:
 * the hidden activation (hit counting + the single 10 % roll), the independent eye / head-shake rolls, the state machine, the
 * damage of the unarmed moves (applied on the animation's impact tick), the grab, the speed, and the Berserker voice.
 * The clients only receive the state id, the tick at which it began and a few flag bits, and animate from those.
 *
 * <pre>
 *  hunting + health &lt; 30 % + 5..7 qualifying hits without being hit  --one 10 % roll-->  TRANSFORM (30 ticks = 1.5 s) -> CHASE
 *  CHASE  -> a move (punch / smash / swing / grab / pound / lunge) -> RECOVERY -> CHASE
 *  CHASE  -> FERAL_SPRINT | RAGE_ROAR | STARE | a head-tracking window -> CHASE
 * </pre>
 *
 * While it is active it owns the whole tick: the normal hunt logic (flail, spears, abilities, teleports) is paused, not removed,
 * and everything is restored by {@link #end}.
 */
public final class BerserkController {
    private static final UUID SPEED_ID = UUID.fromString("b3a6d1c4-52f1-4a0e-9d7b-8e2f6c0a41d9");

    private final WemmbuDwellerEntity mob;
    private final DwellerBrain brain;
    private final BerserkTracker tracker = new BerserkTracker();
    private final BerserkTracker.Settings settings = new BerserkTracker.Settings();
    private final BerserkTracker.Rng trackerRng;
    private final int[] cooldown = new int[BerserkState.values().length];
    /** victims already hit by the current move (each is hit at most once per move) */
    private final Set<UUID> hitSet = new HashSet<>();

    private BerserkState state = BerserkState.NONE;
    private BerserkState previous = BerserkState.NONE;
    private long stateStart, berserkStart;
    private int persistentFlags;
    private boolean headFree;
    private int liftTier = 3;
    private int moveGap, recoveryLength, featureTicks, headFreeLeft, headTrackCooldown, stuckTicks, pendingWait;
    private float headFreeSide = 1.0F;
    private boolean moveHit, grabbedEver;
    private double appliedSpeed = 1.0D;
    private BerserkState lastMove = BerserkState.NONE, beforeLast = BerserkState.NONE;
    @Nullable private UUID pendingTarget;
    @Nullable private LivingEntity grabbed;
    private float swingPrev;

    public BerserkController(WemmbuDwellerEntity mob, DwellerBrain brain) {
        this.mob = mob;
        this.brain = brain;
        this.trackerRng = new BerserkTracker.Rng() {
            @Override public double nextDouble() { return mob.getRandom().nextDouble(); }
            @Override public int nextInt(int lo, int hi) { return hi <= lo ? lo : lo + mob.getRandom().nextInt(hi - lo + 1); }
        };
    }

    // ============================================================================================ queries
    public boolean active() { return state != BerserkState.NONE; }

    public boolean pending() { return pendingTarget != null; }

    public BerserkState state() { return state; }

    public BerserkTracker tracker() { return tracker; }

    public int flags() { return persistentFlags; }

    // ============================================================================================ tracking + activation
    private void loadSettings() {
        settings.hitsMin = WemmbuConfig.BERSERK_HITS_MIN.get();
        settings.hitsMax = Math.max(settings.hitsMin, WemmbuConfig.BERSERK_HITS_MAX.get());
        settings.windowTicks = WemmbuConfig.BERSERK_WINDOW_TICKS.get();
        settings.graceTicks = WemmbuConfig.BERSERK_GRACE_TICKS.get();
        settings.chance = WemmbuConfig.BERSERK_CHANCE.get();
        settings.healthFraction = WemmbuConfig.BERSERK_HEALTH_FRACTION.get();
        settings.oncePerEncounter = WemmbuConfig.BERSERK_ONCE_PER_ENCOUNTER.get();
        settings.heavyDamage = WemmbuConfig.BERSERK_HEAVY_DAMAGE.get().floatValue();
        settings.critMinDamage = WemmbuConfig.BERSERK_CRIT_MIN_DAMAGE.get().floatValue();
    }

    private float healthFraction() { return mob.getHealth() / Math.max(1.0F, mob.getMaxHealth()); }

    /** The vanilla critical-hit conditions of a player attack (falling, airborne, not sprinting ...), or a critical arrow. */
    private static boolean isCritical(ServerPlayer p, DamageSource source) {
        if (source.getDirectEntity() instanceof AbstractArrow arrow && arrow.isCritArrow()) return true;
        return p.fallDistance > 0.0F && !p.onGround() && !p.onClimbable() && !p.isInWater()
                && !p.hasEffect(MobEffects.BLINDNESS) && !p.isPassenger() && !p.isSprinting();
    }

    /** The entity took damage (called from hurt(), after the hit was applied). Counts qualifying hits; makes the one roll at the threshold. */
    public void onDwellerHurt(ServerLevel level, DamageSource source, float amount) {
        if (state != BerserkState.NONE || pendingTarget != null || !WemmbuConfig.BERSERK_ENABLED.get()) return;
        if (!(source.getEntity() instanceof ServerPlayer p)) return;
        loadSettings();
        BerserkTracker.Result r = tracker.onPlayerHit(p.getUUID(), amount, isCritical(p, source), brain.tryingToReach(),
                healthFraction(), level.getGameTime(), settings, trackerRng);
        switch (r) {
            case COUNTED -> WemmbuDwellerMod.LOGGER.debug("[berserk] qualifying hit {}/{}", tracker.hits(), tracker.threshold());
            case ROLL_FAILED -> WemmbuDwellerMod.LOGGER.debug("[berserk] threshold reached, the {}% roll failed", settings.chance * 100.0D);
            case ACTIVATE -> {
                WemmbuDwellerMod.LOGGER.info("[berserk] threshold reached and the {}% roll succeeded: Berserker Mode starts", settings.chance * 100.0D);
                pendingTarget = p.getUUID();
                pendingWait = 0;
            }
            default -> { }
        }
    }

    /** The entity landed damage on a player: "he is unable to hit them" no longer holds. */
    public void onDwellerHitPlayer(UUID player) { tracker.onDwellerHitPlayer(player); }

    /**
     * Called by the brain every tick that has a target.
     *
     * @param trying he is actively hunting this player (trying to reach / attack them)
     * @return true when Berserker Mode owns this tick and the brain must not run the normal hunt logic
     */
    public boolean tick(ServerLevel level, ServerPlayer target, boolean trying) {
        long now = level.getGameTime();
        if (state == BerserkState.NONE) {
            if (!WemmbuConfig.BERSERK_ENABLED.get()) { pendingTarget = null; return false; }
            loadSettings();
            tracker.tick(now, target.getUUID(), trying && mob.isAlive() && !mob.isVanished(), healthFraction(), settings);
            if (pendingTarget == null) return false;
            if (!pendingTarget.equals(target.getUUID()) || !trying || !mob.isAlive()) {
                // the situation changed between the roll and the start: it does not count
                pendingTarget = null;
                tracker.markUsed(false);
                return false;
            }
            if (!mob.posture().steady() && ++pendingWait < 40) return false;   // let a posture change finish first
            begin(level, target, now, null, null);
            return true;
        }
        tickActive(level, target, now);
        return true;
    }

    // ============================================================================================ start / end
    /**
     * Starts the transformation now. {@code redEyes} / {@code headShake} force the two independent rolls (null = roll them).
     * Used by the activation and by the /wemmbu berserk command.
     */
    public void begin(ServerLevel level, ServerPlayer target, long now, @Nullable Boolean redEyes, @Nullable Boolean headShake) {
        pendingTarget = null;
        tracker.markUsed(true);
        // two independent rolls, neither of them related to the 10 % activation roll
        int rolled = BerserkTracker.rollFeatures(trackerRng, WemmbuConfig.BERSERK_RED_EYES_CHANCE.get(), WemmbuConfig.BERSERK_HEAD_SHAKE_CHANCE.get());
        boolean red = redEyes != null ? redEyes : (rolled & BerserkTracker.FEATURE_RED_EYES) != 0;
        boolean shake = headShake != null ? headShake : (rolled & BerserkTracker.FEATURE_HEAD_SHAKE) != 0;
        persistentFlags = (red ? BerserkFlags.RED_EYES : 0) | (shake ? BerserkFlags.HEAD_SHAKE : 0);
        WemmbuDwellerMod.LOGGER.info("[berserk] transformation: redEyes={} headShake={}", red, shake);

        berserkStart = now;
        Arrays.fill(cooldown, 0);
        cooldown[BerserkState.RAGE_ROAR.id] = 260;
        cooldown[BerserkState.STARE.id] = 400;
        cooldown[BerserkState.FERAL_SPRINT.id] = 120;
        headTrackCooldown = 160;
        lastMove = beforeLast = BerserkState.NONE;
        moveGap = 0;
        headFree = false;
        previous = BerserkState.NONE;

        // the normal hunt is paused: no flail swing in flight, no spear, nothing half-way
        brain.flail.cancel(mob);
        brain.spear.reset();
        mob.getNavigation().stop();
        mob.setTarget(target);
        mob.faceTowards(target);
        if (mob.isCloaked()) mob.setCloaked(false);
        mob.setSprinting(false);

        // the voice: everything else fades out fast, then the provided scream plays once, exactly as long as the animation
        mob.audio().stopAll(4);
        mob.audio().berserkScream();
        mob.setGlitchTicks(10);
        enter(BerserkState.TRANSFORM, now);
        syncFlags();
    }

    /** Leaves Berserker Mode completely: state, flags, speed, grab and every Berserker sound are reset. Safe to call at any time. */
    public void end(ServerLevel level) {
        pendingTarget = null;
        if (state == BerserkState.NONE) return;
        release();
        state = BerserkState.NONE;
        previous = BerserkState.NONE;
        headFree = false;
        persistentFlags = 0;
        hitSet.clear();
        removeSpeed();
        mob.setBerserk(BerserkState.NONE.id, 0);
        mob.audio().stopAll(8);
    }

    /** The entity is being removed: only what could outlive it (a held victim, the speed modifier). */
    public void onRemoved() {
        release();
        removeSpeed();
        pendingTarget = null;
    }

    // ============================================================================================ the active tick
    private void tickActive(ServerLevel level, ServerPlayer p, long now) {
        for (int i = 0; i < cooldown.length; i++) if (cooldown[i] > 0) cooldown[i]--;
        if (moveGap > 0) moveGap--;
        if (headTrackCooldown > 0) headTrackCooldown--;
        int max = WemmbuConfig.BERSERK_MAX_TICKS.get();
        if (max > 0 && now - berserkStart > max) { end(level); return; }

        int t = (int) (now - stateStart);
        mob.setAggressive(true);
        switch (state) {
            case TRANSFORM -> tickTransform(level, p, t);
            case CHASE, FERAL_SPRINT -> tickRun(level, p, now, t);
            case RECOVERY -> tickRecovery(level, p, now, t);
            case RAGE_ROAR -> tickRoar(level, p, now, t);
            case STARE -> tickStare(level, p, now, t);
            case HEAVY_PUNCH -> tickPunch(level, p, now, t);
            case DOUBLE_SMASH -> tickSmash(level, p, now, t);
            case RAGE_SWING -> tickSwing(level, p, now, t);
            case GRAB_SLAM -> tickGrab(level, p, now, t);
            case GROUND_POUND -> tickPound(level, p, now, t);
            case RAGE_LUNGE -> tickLunge(level, p, now, t);
            default -> enter(BerserkState.CHASE, now);
        }
        if (state != BerserkState.NONE) syncFlags();
    }

    private void enter(BerserkState s, long now) {
        previous = state;
        state = s;
        stateStart = now;
        hitSet.clear();
        moveHit = false;
        if (s != BerserkState.TRANSFORM) {
            // the continuous scream follows the state: on while chasing, off during attacks / recovery / roar / stare
            if (s.chaseScream) { if (!mob.audio().rageLoopRunning()) mob.audio().startRageLoop(1.0F, 1.0F, previous == BerserkState.STARE ? 1 : 4); }
            else mob.audio().stopRageLoop(4);
        }
        if (!s.chaseScream) headFree = false;
        mob.setBerserk(s.id, composeFlags());
    }

    private int composeFlags() {
        int f = persistentFlags;
        if (state.chaseScream) f |= BerserkFlags.SCREAMING;   // the mouth stays open in the chase whether or not the loop sound is on
        if (headFree) f |= BerserkFlags.HEAD_FREE;
        return BerserkFlags.withLift(f, liftTier);
    }

    private void syncFlags() { mob.setBerserkFlags(composeFlags()); }

    // ============================================================================================ speed
    private void applySpeed(double mult) {
        if (Math.abs(mult - appliedSpeed) < 1.0E-6) return;
        AttributeInstance sp = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (sp == null) return;
        sp.removeModifier(SPEED_ID);
        if (mult != 1.0D) sp.addTransientModifier(new AttributeModifier(SPEED_ID, "wemmbu_berserk_speed", mult - 1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL));
        appliedSpeed = mult;
    }

    private void removeSpeed() { applySpeed(1.0D); }

    // ============================================================================================ small helpers
    /** Stand still: no path, no sliding, posture frozen. */
    private void anchor() {
        mob.getNavigation().stop();
        Vec3 d = mob.getDeltaMovement();
        mob.setDeltaMovement(0.0D, d.y, 0.0D);
        mob.posture().holdForAttack(true);
    }

    /** Horizontal velocity along his facing. */
    private void drive(double v) {
        float yaw = mob.getYRot() * Mth.DEG_TO_RAD;
        Vec3 d = mob.getDeltaMovement();
        mob.setDeltaMovement(-Mth.sin(yaw) * v, d.y, Mth.cos(yaw) * v);
    }

    /** Turn towards the target while {@code t < until}; after that the aim is locked (so a move can be sidestepped). */
    private void aim(LivingEntity target, int t, int until, float degPerTick) {
        if (t >= until) return;
        double dx = target.getX() - mob.getX(), dz = target.getZ() - mob.getZ();
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float yaw = Mth.approachDegrees(mob.getYRot(), want, degPerTick);
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
    }

    private void sound(ServerLevel level, SoundEvent ev, float vol, float pitch) {
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), ev, SoundSource.HOSTILE, vol, pitch);
    }

    private void swingSound(ServerLevel level, float pitch) {
        sound(level, ModSounds.FLAIL_SWING_HEAVY.get(), 1.5F, pitch + level.random.nextFloat() * 0.1F);
    }

    private BlockState groundState(ServerLevel level) {
        BlockState st = level.getBlockState(mob.blockPosition().below());
        return st.isAir() ? Blocks.DIRT.defaultBlockState() : st;
    }

    private void dust(ServerLevel level, double x, double y, double z, int count, double spread) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, groundState(level)), x, y, z, count, spread, 0.1D, spread, 0.25D);
    }

    private Vec3 forward() {
        float yaw = mob.yBodyRot * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0.0D, Mth.cos(yaw));
    }

    /** A move's reach in blocks: the reach of the animation (BerserkMove) plus the configured bonus. */
    private static double reach(double base) {
        return Math.max(0.5D, base + WemmbuConfig.BERSERK_REACH_BONUS.get());
    }

    /** Everybody this move may hit: living, not another Dweller, not already hit by this move, not a spectator. */
    private java.util.List<LivingEntity> candidates(ServerLevel level, double range, double vertical) {
        AABB box = new AABB(mob.position(), mob.position()).inflate(range + 1.5D, vertical, range + 1.5D);
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> e != mob && e.isAlive() && !(e instanceof WemmbuDwellerEntity)
                && !hitSet.contains(e.getUUID()) && !(e instanceof Player pl && pl.isSpectator()));
    }

    /** Is the victim in the cone in front of him (range in blocks, half angle in radians)? */
    private boolean inCone(LivingEntity v, double range, double arc) {
        Vec3 fwd = forward();
        Vec3 to = v.position().subtract(mob.position());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        if (flat > range + v.getBbWidth() * 0.5D || Math.abs(to.y) > 2.6D) return false;
        if (flat < 1.0D) return true;
        double dot = (to.x * fwd.x + to.z * fwd.z) / flat;
        return Math.acos(Mth.clamp(dot, -1.0D, 1.0D)) <= arc;
    }

    /** One hit: damage = flail damage x move factor x the Berserker multiplier, shield-stun roll, knockback, slow, 5 % darkness. */
    private boolean hit(ServerLevel level, LivingEntity victim, float factor, double knock) {
        hitSet.add(victim.getUUID());
        float dmg = WemmbuConfig.FLAIL_DAMAGE.get().floatValue() * factor * WemmbuConfig.BERSERK_DAMAGE.get().floatValue();
        boolean blocked = victim.isBlocking();
        boolean ok = victim.hurt(level.damageSources().mobAttack(mob), dmg);
        if (ok || blocked) ShieldStun.roll(victim, blocked);
        double kb = knock * WemmbuConfig.FLAIL_KNOCKBACK.get() * WemmbuConfig.BERSERK_KNOCKBACK.get();
        victim.knockback(kb, mob.getX() - victim.getX(), mob.getZ() - victim.getZ());
        victim.hurtMarked = true;
        if (ok) {
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
            if (level.random.nextFloat() < 0.05F) victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
        }
        moveHit = true;
        return ok;
    }

    private int strikeCone(ServerLevel level, double range, double arc, float factor, double knock) {
        int n = 0;
        for (LivingEntity v : candidates(level, range, 2.6D)) {
            if (!inCone(v, range, arc)) continue;
            hit(level, v, factor, knock);
            n++;
        }
        return n;
    }

    // ============================================================================================ TRANSFORM
    private void tickTransform(ServerLevel level, ServerPlayer p, int t) {
        anchor();
        if (t == BerserkScream.LOOP_START_TICK) mob.audio().startRageLoop(1.0F, 1.0F, BerserkScream.LOOP_FADE_IN_TICKS);
        if (t == BerserkScream.peakTick()) {
            // the loudest moment of the scream: a visible sonic pulse and kicked-up ground
            level.sendParticles(ParticleTypes.SONIC_BOOM, mob.getX(), mob.getY() + 2.9D, mob.getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
            for (int i = 0; i < 3; i++) dust(level, mob.getX(), mob.getY() + 0.1D, mob.getZ(), 30, 1.8D + i * 0.9D);
            sound(level, ModSounds.HEAVY_STEP.get(), 1.2F, 0.5F);
        }
        if (t % 3 == 0) level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mob.getX(), mob.getY() + 2.6D, mob.getZ(), 2, 0.25D, 0.15D, 0.25D, 0.02D);
        if (t >= BerserkScream.TICKS) {
            enter(BerserkState.CHASE, level.getGameTime());
            moveGap = 12;
        }
    }

    // ============================================================================================ CHASE / FERAL SPRINT
    private void tickRun(ServerLevel level, ServerPlayer p, long now, int t) {
        double dist = mob.distanceTo(p);
        boolean sees = mob.hasLineOfSight(p);
        boolean feral = state == BerserkState.FERAL_SPRINT;
        applySpeed(feral ? WemmbuConfig.BERSERK_SPEED.get() * WemmbuConfig.BERSERK_FERAL_SPEED.get() : WemmbuConfig.BERSERK_SPEED.get());
        mob.getLookControl().setLookAt(p, 120.0F, 90.0F);

        if (feral) {
            if (--featureTicks <= 0 || dist < 3.6D) {
                cooldown[BerserkState.FERAL_SPRINT.id] = BerserkMove.cooldown(BerserkState.FERAL_SPRINT);
                enter(BerserkState.CHASE, now);
                return;
            }
        } else if (trySpecials(level, p, now, dist, sees)) {
            return;
        }
        chaseMove(level, p, dist);
    }

    private boolean trySpecials(ServerLevel level, ServerPlayer p, long now, double dist, boolean sees) {
        var r = mob.getRandom();
        if (moveGap <= 0 && sees && dist <= 11.5D && mob.posture().steady()) {
            BerserkState pick = pickAttack(dist);
            if (pick != BerserkState.NONE) { startMove(level, p, pick, now); return true; }
        }
        // the special poses need his full height
        if (!sees || !mob.posture().isStanding() || moveGap > 0) return false;
        if (WemmbuConfig.BERSERK_ROAR.get() && cooldown[BerserkState.RAGE_ROAR.id] <= 0 && dist >= 8.0D && dist <= 30.0D && r.nextInt(240) == 0) {
            cooldown[BerserkState.RAGE_ROAR.id] = BerserkMove.cooldown(BerserkState.RAGE_ROAR);
            mob.getNavigation().stop();
            mob.faceTowards(p);
            enter(BerserkState.RAGE_ROAR, now);
            mob.audio().berserkRoar();
            return true;
        }
        if (WemmbuConfig.BERSERK_STARE.get() && cooldown[BerserkState.STARE.id] <= 0 && dist >= 10.0D && dist <= 28.0D && r.nextInt(300) == 0) {
            cooldown[BerserkState.STARE.id] = BerserkMove.cooldown(BerserkState.STARE);
            mob.getNavigation().stop();
            mob.faceTowards(p);
            enter(BerserkState.STARE, now);
            return true;
        }
        if (WemmbuConfig.BERSERK_FERAL.get() && cooldown[BerserkState.FERAL_SPRINT.id] <= 0 && dist >= 10.0D && r.nextInt(100) == 0) {
            featureTicks = 50 + r.nextInt(40);
            enter(BerserkState.FERAL_SPRINT, now);
            return true;
        }
        if (WemmbuConfig.BERSERK_HEAD_TRACK.get() && !headFree && headTrackCooldown <= 0 && dist >= 9.0D && dist <= 32.0D && r.nextInt(120) == 0) {
            headFree = true;
            headFreeLeft = 40 + r.nextInt(40);
            headFreeSide = r.nextBoolean() ? 1.0F : -1.0F;
            headTrackCooldown = 260;
        }
        return false;
    }

    /** Runs at the player. During a head-tracking window the body runs a curved line beside him while the head stays on him. */
    private void chaseMove(ServerLevel level, ServerPlayer p, double dist) {
        if (WemmbuConfig.BERSERK_BLOCK_BREAKING.get()) BlockBreaker.tick(level, mob, p);
        if (headFree && (--headFreeLeft <= 0 || dist < 8.0D)) headFree = false;

        if (headFree) {
            Vec3 to = p.position().subtract(mob.position());
            double flat = Math.max(1.0E-3D, Math.sqrt(to.x * to.x + to.z * to.z));
            double px = -to.z / flat * headFreeSide, pz = to.x / flat * headFreeSide;
            double gx = p.getX() + px * 5.5D, gz = p.getZ() + pz * 5.5D;
            if (mob.tickCount % 3 == 0 || mob.getNavigation().isDone()) mob.getNavigation().moveTo(gx, p.getY(), gz, 1.0D);
        } else if (mob.tickCount % 3 == 0 || mob.getNavigation().isDone()) {
            mob.getNavigation().moveTo(p, 1.0D);
        }
        // cannot get to him at all for a long time: blink next to him (the normal hunt teleport, only as a last resort)
        if (mob.getNavigation().isDone() && dist > 6.0D && !mob.posture().busy()) {
            if (++stuckTicks > 120 && brain.teleport.ready()) {
                brain.teleport.teleportNear(level, mob, p, 5, 9, true);
                stuckTicks = 0;
            }
        } else {
            stuckTicks = 0;
        }
    }

    private BerserkState pickAttack(double dist) {
        int[] cds = cooldown.clone();
        if (!WemmbuConfig.BERSERK_GRAB.get()) cds[BerserkState.GRAB_SLAM.id] = 1;
        if (!WemmbuConfig.BERSERK_GROUND_POUND.get()) cds[BerserkState.GROUND_POUND.id] = 1;
        if (!WemmbuConfig.BERSERK_LUNGE.get()) cds[BerserkState.RAGE_LUNGE.id] = 1;
        if (mob.getPostureDepth() > 0.02F) {
            // bent over in a low passage: only the moves that work from a crouch
            cds[BerserkState.DOUBLE_SMASH.id] = 1;
            cds[BerserkState.GROUND_POUND.id] = 1;
            cds[BerserkState.GRAB_SLAM.id] = 1;
            cds[BerserkState.RAGE_SWING.id] = 1;
        }
        return BerserkMove.pick(dist, cds, lastMove, beforeLast, mob.getRandom()::nextInt);
    }

    /** Starts one of the unarmed moves now (the cooldown is set here; commands may bypass the cooldown by calling it directly). */
    public void startMove(ServerLevel level, ServerPlayer p, BerserkState s, long now) {
        headFree = false;
        mob.getNavigation().stop();
        mob.faceTowards(p);
        cooldown[s.id] = BerserkMove.cooldown(s);
        beforeLast = lastMove;
        lastMove = s;
        swingPrev = BerserkMove.swingAngle(0);
        grabbedEver = false;
        enter(s, now);
    }

    /** Command hook: the move starts at once whatever its cooldown is. @return false if Berserker Mode is not running. */
    public boolean forceMove(ServerLevel level, ServerPlayer p, BerserkState s) {
        if (state == BerserkState.NONE || state == BerserkState.TRANSFORM) return false;
        release();
        if (s == BerserkState.RAGE_ROAR) { enter(BerserkState.RAGE_ROAR, level.getGameTime()); mob.audio().berserkRoar(); return true; }
        if (s == BerserkState.STARE || s == BerserkState.CHASE || s == BerserkState.RECOVERY) { enter(s, level.getGameTime()); return true; }
        if (s == BerserkState.FERAL_SPRINT) { featureTicks = 70; enter(s, level.getGameTime()); return true; }
        if (!s.isMove()) return false;
        startMove(level, p, s, level.getGameTime());
        return true;
    }

    private void finish(ServerLevel level, long now) {
        recoveryLength = BerserkMove.recovery(state) + (moveHit ? 0 : 8);   // a whiff leaves him open for longer
        release();
        enter(BerserkState.RECOVERY, now);
    }

    // ============================================================================================ RECOVERY / ROAR / STARE
    private void tickRecovery(ServerLevel level, ServerPlayer p, long now, int t) {
        anchor();
        mob.getLookControl().setLookAt(p, 60.0F, 60.0F);
        if (t >= recoveryLength) {
            moveGap = 5;
            enter(BerserkState.CHASE, now);
        }
    }

    private void tickRoar(ServerLevel level, ServerPlayer p, long now, int t) {
        anchor();
        aim(p, t, 20, 12.0F);
        if (t == 8) level.sendParticles(ParticleTypes.SONIC_BOOM, mob.getX(), mob.getY() + 2.9D, mob.getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
        if (t >= BerserkState.RAGE_ROAR.duration) { moveGap = 8; enter(BerserkState.CHASE, now); }
    }

    private void tickStare(ServerLevel level, ServerPlayer p, long now, int t) {
        anchor();
        mob.getLookControl().setLookAt(p, 180.0F, 90.0F);
        aim(p, t, 14, 20.0F);
        if (t >= BerserkState.STARE.duration) {
            moveGap = 6;
            enter(BerserkState.CHASE, now);
            drive(0.9D);   // suddenly, without any build-up, he is running again
        }
    }

    // ============================================================================================ HEAVY PUNCH
    private void tickPunch(ServerLevel level, ServerPlayer p, long now, int t) {
        anchor();
        aim(p, t, BerserkMove.PUNCH_WIND, 26.0F);
        if (t == BerserkMove.PUNCH_WIND) swingSound(level, 0.75F);
        if (t >= BerserkMove.PUNCH_WIND && t <= BerserkMove.PUNCH_HIT) drive(BerserkMove.PUNCH_STEP);   // he steps into the punch
        if (t == BerserkMove.PUNCH_HIT) {
            int n = strikeCone(level, reach(BerserkMove.PUNCH_RANGE), BerserkMove.PUNCH_ARC, 0.9F, 1.0D);
            sound(level, ModSounds.FLAIL_IMPACT.get(), n > 0 ? 1.7F : 1.0F, 0.7F);
            dust(level, mob.getX() + forward().x * BerserkMove.PUNCH_IMPACT, mob.getY() + 0.1D, mob.getZ() + forward().z * BerserkMove.PUNCH_IMPACT, 12, 0.6D);
        }
        if (t >= state.duration) finish(level, now);
    }

    // ============================================================================================ DOUBLE-ARM SMASH
    private void tickSmash(ServerLevel level, ServerPlayer p, long now, int t) {
        anchor();
        aim(p, t, BerserkMove.SMASH_RAISE, 22.0F);
        if (t == BerserkMove.SMASH_SLAM) swingSound(level, 0.65F);
        if (t >= BerserkMove.SMASH_RAISE && t < BerserkMove.SMASH_HIT) drive(BerserkMove.SMASH_STEP);   // he steps into the slam
        if (t == BerserkMove.SMASH_HIT) {
            int n = strikeCone(level, reach(BerserkMove.SMASH_RANGE), BerserkMove.SMASH_ARC, 1.1F, 1.2D);
            Vec3 f = forward();
            double cx = mob.getX() + f.x * BerserkMove.SMASH_IMPACT, cz = mob.getZ() + f.z * BerserkMove.SMASH_IMPACT;
            sound(level, ModSounds.FLAIL_SLAM.get(), 2.0F, 0.75F);
            sound(level, ModSounds.HEAVY_STEP.get(), 1.2F, 0.6F);
            com.wemmbudweller.sound.LibrarySounds.impact(mob, 1.1F);
            dust(level, cx, mob.getY() + 0.1D, cz, 55, 1.3D);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, cx, mob.getY() + 0.4D, cz, 18, 0.8D, 0.3D, 0.8D, 0.25D);
            if (n == 0) moveHit = true;   // slamming the ground is not a "miss" worth punishing with a longer recovery
        }
        if (t >= state.duration) finish(level, now);
    }

    // ============================================================================================ RAGE SWING
    private void tickSwing(ServerLevel level, ServerPlayer p, long now, int t) {
        anchor();
        aim(p, t, BerserkMove.SWING_WIND, 24.0F);
        if (t == BerserkMove.SWING_WIND) swingSound(level, 0.7F);
        if (t >= BerserkMove.SWING_FROM && t <= BerserkMove.SWING_TO) {
            drive(BerserkMove.SWING_STEP);
            // the arms sweep from his right to his left: everybody in the sector crossed since the last tick is hit
            float prev = swingPrev, cur = BerserkMove.swingAngle(t);
            float lo = Math.min(prev, cur) - 0.22F, hi = Math.max(prev, cur) + 0.22F;
            Vec3 fwd = forward();
            double rx = -Mth.cos(mob.yBodyRot * Mth.DEG_TO_RAD), rz = -Mth.sin(mob.yBodyRot * Mth.DEG_TO_RAD);   // unit vector to his right
            double swingRange = reach(BerserkMove.SWING_RANGE);
            for (LivingEntity v : candidates(level, swingRange, 2.6D)) {
                Vec3 to = v.position().subtract(mob.position());
                double flat = Math.sqrt(to.x * to.x + to.z * to.z);
                if (flat > swingRange + v.getBbWidth() * 0.5D || Math.abs(to.y) > 2.6D) continue;
                float bearing = flat < 0.8D ? (lo + hi) * 0.5F : (float) Mth.atan2(to.x * rx + to.z * rz, to.x * fwd.x + to.z * fwd.z);
                if (bearing < lo || bearing > hi) continue;
                hit(level, v, 0.8F, 1.1D);
                sound(level, ModSounds.FLAIL_IMPACT.get(), 1.6F, 0.8F);
            }
            swingPrev = cur;
        }
        if (t >= state.duration) finish(level, now);
    }

    // ============================================================================================ GRAB / BODY SLAM
    private void tickGrab(ServerLevel level, ServerPlayer p, long now, int t) {
        mob.getNavigation().stop();
        mob.posture().holdForAttack(true);
        aim(p, t, BerserkMove.GRAB_REACH, 26.0F);
        if (t < BerserkMove.GRAB_CHECK) {
            if (t >= 3) drive(BerserkMove.GRAB_STEP); else drive(0.0D);    // he lunges for the grab
            return;
        }
        Vec3 d0 = mob.getDeltaMovement();
        mob.setDeltaMovement(0.0D, d0.y, 0.0D);

        if (t == BerserkMove.GRAB_CHECK) {
            LivingEntity victim = findGrabVictim(level, p);
            if (victim == null) {
                // nothing in his hands: he is left open
                moveHit = false;
                finish(level, now);
                return;
            }
            if (!holdFree(level, victim)) { moveHit = false; finish(level, now); return; }   // not into a wall
            liftTier = chooseLiftTier(level, victim);
            if (!victim.startRiding(mob, true)) { moveHit = false; finish(level, now); return; }
            grabbed = victim;
            grabbedEver = true;
            hitSet.add(victim.getUUID());
            if (victim instanceof Player pl) pl.stopUsingItem();
            sound(level, ModSounds.FLAIL_IMPACT.get(), 1.4F, 0.6F);
            victim.hurt(level.damageSources().mobAttack(mob), WemmbuConfig.FLAIL_DAMAGE.get().floatValue() * 0.5F * WemmbuConfig.BERSERK_DAMAGE.get().floatValue());
            moveHit = true;
            syncFlags();
            return;
        }
        if (t < BerserkMove.GRAB_HIT) {
            // holding: he cannot be sneaked out of, shielded against, or fall-damaged
            if (grabbed == null || !grabbed.isAlive() || grabbed.getVehicle() != mob) {
                grabbed = null;
                if (grabbedEver) { moveHit = true; finish(level, now); }
                return;
            }
            grabbed.setShiftKeyDown(false);
            grabbed.fallDistance = 0.0F;
            if (grabbed instanceof Player pl) pl.stopUsingItem();
            if (t == BerserkMove.GRAB_SLAM_START) swingSound(level, 0.6F);
            return;
        }
        if (t == BerserkMove.GRAB_HIT) {
            // the slam
            LivingEntity victim = grabbed;
            release();
            double slamAt = BerserkHold.forward(BerserkMove.GRAB_HIT);   // where the hands bring him down
            double x = mob.getX() + forward().x * slamAt, z = mob.getZ() + forward().z * slamAt;
            sound(level, ModSounds.FLAIL_SLAM.get(), 2.0F, 0.7F);
            sound(level, ModSounds.HEAVY_STEP.get(), 1.4F, 0.55F);
            com.wemmbudweller.sound.LibrarySounds.impact(mob, 1.2F);
            dust(level, x, mob.getY() + 0.1D, z, 50, 1.2D);
            if (victim != null && victim.isAlive()) {
                victim.fallDistance = 0.0F;
                hitSet.remove(victim.getUUID());
                hit(level, victim, 1.4F, 1.3D);
            }
        }
        if (t >= state.duration) finish(level, now);
    }

    @Nullable
    private LivingEntity findGrabVictim(ServerLevel level, ServerPlayer focus) {
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        double range = reach(BerserkMove.GRAB_RANGE);
        for (LivingEntity v : candidates(level, range, 2.2D)) {
            if (v.isPassenger() || v.isVehicle() || !inCone(v, range, BerserkMove.GRAB_ARC)) continue;
            double d = mob.distanceToSqr(v) - (v == focus ? 4.0D : 0.0D);   // the player he is hunting is preferred
            if (d < bd) { bd = d; best = v; }
        }
        return best;
    }

    /** Where the hands hold the victim {@code t} ticks into the move, as his bounding box at that height (fraction of the lift: 0..1). */
    private AABB heldBox(LivingEntity victim, float t, float fraction) {
        Vec3 f = forward();
        double fwd = BerserkHold.forward(t);
        double feet = BerserkHold.scaledFeet(t, victim.getBbHeight(), fraction);
        return victim.getDimensions(victim.getPose()).makeBoundingBox(mob.getX() + f.x * fwd, mob.getY() + feet, mob.getZ() + f.z * fwd);
    }

    /** The place the hands take him to must be free of blocks: he is not pulled into a wall. */
    private boolean holdFree(ServerLevel level, LivingEntity victim) {
        return level.noCollision(victim, heldBox(victim, BerserkMove.GRAB_CHECK, 1.0F));
    }

    /** How much of the lift the victim can get without his head ending up inside blocks (the index into {@link BerserkFlags#LIFT_FRACTION}). */
    private int chooseLiftTier(ServerLevel level, LivingEntity victim) {
        for (int tier = 3; tier > 0; tier--) {
            if (level.noCollision(victim, heldBox(victim, BerserkHold.topTick(), BerserkFlags.LIFT_FRACTION[tier]))) return tier;
        }
        return 0;
    }

    /** Lets go of a held victim (end of the slam, end of the move, mode end, death, removal). */
    private void release() {
        LivingEntity g = grabbed;
        grabbed = null;
        if (g != null && g.getVehicle() == mob) g.stopRiding();
    }

    // ============================================================================================ GROUND POUND
    private void tickPound(ServerLevel level, ServerPlayer p, long now, int t) {
        anchor();
        aim(p, t, BerserkMove.POUND_RAISE - 4, 20.0F);
        if (t == BerserkMove.POUND_RAISE) sound(level, ModSounds.FLAIL_SWING_HEAVY.get(), 1.2F, 0.5F);
        double radius = WemmbuConfig.BERSERK_POUND_RADIUS.get();
        if (t == BerserkMove.POUND_HIT) {
            sound(level, ModSounds.FLAIL_SLAM.get(), 2.4F, 0.55F);
            sound(level, ModSounds.HEAVY_STEP.get(), 1.8F, 0.45F);
            com.wemmbudweller.sound.LibrarySounds.shockwave(mob);
            com.wemmbudweller.sound.LibrarySounds.impact(mob, 1.3F);
            level.sendParticles(ParticleTypes.EXPLOSION, mob.getX(), mob.getY() + 0.2D, mob.getZ(), 3, 0.8D, 0.1D, 0.8D, 0.0D);
            for (LivingEntity v : candidates(level, radius, 3.0D)) {
                Vec3 to = v.position().subtract(mob.position());
                double flat = Math.sqrt(to.x * to.x + to.z * to.z);
                if (flat > radius + v.getBbWidth() * 0.5D) continue;
                if (v.getY() - mob.getY() > 1.0D) continue;   // jumping the shockwave works
                double fall = 1.0D - 0.45D * Mth.clamp(flat / radius, 0.0D, 1.0D);
                hit(level, v, (float) (0.9D * fall), 0.9D + 0.9D * fall);
                v.setDeltaMovement(v.getDeltaMovement().add(0.0D, 0.35D * fall, 0.0D));
                v.hurtMarked = true;
            }
            moveHit = true;
        }
        if (t >= BerserkMove.POUND_HIT && t <= BerserkMove.POUND_HIT + 9) {
            // the visible ring of the shockwave
            double r = Math.max(1.0D, (t - BerserkMove.POUND_HIT + 1) * radius / 9.0D);
            int n = Math.max(10, (int) (r * 5.0D));
            for (int i = 0; i < n; i++) {
                double a = i * Mth.TWO_PI / n;
                dust(level, mob.getX() + Math.cos(a) * r, mob.getY() + 0.1D, mob.getZ() + Math.sin(a) * r, 1, 0.1D);
            }
        }
        if (t >= state.duration) finish(level, now);
    }

    // ============================================================================================ RAGE LUNGE
    private void tickLunge(ServerLevel level, ServerPlayer p, long now, int t) {
        mob.getNavigation().stop();
        mob.posture().holdForAttack(true);
        aim(p, t, BerserkMove.LUNGE_FROM, 30.0F);
        Vec3 d = mob.getDeltaMovement();
        if (t < BerserkMove.LUNGE_FROM) {
            mob.setDeltaMovement(0.0D, d.y, 0.0D);                   // he coils low
        } else if (t == BerserkMove.LUNGE_FROM) {
            swingSound(level, 0.6F);
            mob.setOnGround(false);
            mob.setDeltaMovement(d.x, 0.24D, d.z);
            drive(0.85D);
        } else if (t <= BerserkMove.LUNGE_TO) {
            drive(moveHit ? 0.2D : 0.85D);
        } else {
            mob.setDeltaMovement(0.0D, d.y, 0.0D);
        }
        if (t >= BerserkMove.LUNGE_HIT && t <= BerserkMove.LUNGE_TO + 1 && !moveHit) {
            int n = strikeCone(level, reach(BerserkMove.LUNGE_RANGE), BerserkMove.LUNGE_ARC, 1.0F, 1.2D);
            if (n > 0) sound(level, ModSounds.FLAIL_IMPACT.get(), 1.8F, 0.65F);
        }
        if (t == BerserkMove.LUNGE_TO + 2 && mob.onGround()) sound(level, ModSounds.HEAVY_STEP.get(), 1.3F, 0.7F);
        if (t >= state.duration) finish(level, now);
    }

    // ============================================================================================ commands / persistence
    public String describe() {
        return "berserk=" + state + " hits=" + tracker.hits() + "/" + tracker.threshold() + " rolls=" + tracker.rolls() + " (passed " + tracker.rollsPassed() + ")"
                + " used=" + tracker.used() + " pending=" + (pendingTarget != null) + " flags=" + persistentFlags + " headFree=" + headFree;
    }

    /** Forget the encounter (so the hit counter and the "once" flag start fresh): /wemmbu berserk reset. */
    public void resetEncounter() { tracker.resetAll(); pendingTarget = null; }

    public void save(CompoundTag tag) { tag.putBoolean("BerserkUsed", tracker.used()); }

    public void load(CompoundTag tag) {
        tracker.resetAll();
        tracker.markUsed(tag.getBoolean("BerserkUsed"));
        pendingTarget = null;
    }
}
