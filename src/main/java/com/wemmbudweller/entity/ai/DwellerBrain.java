package com.wemmbudweller.entity.ai;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.DwellerState;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.ability.AttackType;
import com.wemmbudweller.entity.ability.FalseWemmbuAbility;
import com.wemmbudweller.entity.ability.BlockBreaker;
import com.wemmbudweller.entity.ability.FlailAttack;
import com.wemmbudweller.entity.ability.RealityDistortion;
import com.wemmbudweller.entity.ability.SkyStrikes;
import com.wemmbudweller.entity.ability.SpearController;
import com.wemmbudweller.entity.ability.TeleportAbility;
import com.wemmbudweller.entity.berserk.BerserkController;
import com.wemmbudweller.network.GlitchPulsePacket;
import com.wemmbudweller.network.ModNetwork;
import com.wemmbudweller.registry.ModSounds;
import com.wemmbudweller.sound.SoundChannel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/**
 * Server-side state machine of the Dweller.
 * STALKING picks what to do next (hide, watch, trail, peripheral flash); HIDING / WATCHING / PERIPHERAL
 * are stationary "performances"; VANISHED is the invisible gap between them; HUNTING is the aggressive mode.
 */
public final class DwellerBrain {
    private enum GoalKind { NONE, HIDE, WATCH, TRAIL }

    private final WemmbuDwellerEntity mob;
    private final RandomSource rnd;

    public final TeleportAbility teleport = new TeleportAbility();
    public final FlailAttack flail = new FlailAttack();
    public final FalseWemmbuAbility falseWemmbu = new FalseWemmbuAbility();
    public final RealityDistortion distortion = new RealityDistortion();
    public final SkyStrikes sky = new SkyStrikes();
    public final SpearController spear;
    public final com.wemmbudweller.entity.ability.RodController rod;
    public final com.wemmbudweller.entity.ability.SpeedBlitzAbility blitz;
    /** Mob retaliation / proximity aggression toward other mobs (a pausable, time-limited layer above the player AI, below the Berserker). */
    public final MobGrudge grudge;
    /** Berserker Fury Mode: while it is active it owns the tick; the normal hunt below is only paused. */
    public final BerserkController berserk;

    private DwellerState state = DwellerState.STALKING;
    private GoalKind goalKind = GoalKind.NONE;
    private Vec3 goal;
    private UUID targetId;

    private int stateTicks, repickIn = 40, lookTicks, stalkTicks, huntTicks, huntCooldown, vanishFor;
    private static final int FADE_TICKS = 70;
    private int fadeLeft;
    private int noTargetTicks, stutter, stuckTicks, hideFor, watchFor, peripheralFor, peripheralCooldown = 400;
    private int focusTicks, reappearTries, pathFail;
    private boolean gazeResolved, awakened;
    private int abilityCooldown = 300, cloakTicks, distractTicks;
    private Vec3 distractPos;
    private final List<Vec3> history = new ArrayList<>();

    public DwellerBrain(WemmbuDwellerEntity mob) {
        this.mob = mob;
        this.rnd = mob.getRandom();
        this.spear = new SpearController(mob);
        this.rod = new com.wemmbudweller.entity.ability.RodController(mob);
        this.blitz = new com.wemmbudweller.entity.ability.SpeedBlitzAbility(mob);
        this.berserk = new BerserkController(mob, this);
        this.grudge = new MobGrudge(mob, this);
    }

    public DwellerState state() { return state; }

    public int huntTicks() { return huntTicks; }

    /** He is actively hunting a player right now (trying to reach and hit them): the "attempting" condition of the Berserker activation. */
    public boolean tryingToReach() { return state == DwellerState.HUNTING && !mob.isVanished() && distractTicks <= 0; }

    // =================================================================== tick
    public void tick(ServerLevel level) {
        stateTicks++;
        if (huntCooldown > 0) huntCooldown--;
        if (peripheralCooldown > 0) peripheralCooldown--;
        teleport.tick();
        sky.tick(level);

        ServerPlayer target = resolveTarget(level);
        distortion.tick(level, mob, target, state);

        if (target == null) {
            berserk.end(level);
            flail.cancel(mob);
            rod.reset();
            blitz.reset();
            grudge.reset();
            spear.reset();
            mob.getNavigation().stop();
            if (state == DwellerState.HUNTING) { mob.setHunting(false); setState(DwellerState.STALKING); }
            if (++noTargetTicks > WemmbuConfig.NO_TARGET_DESPAWN_TICKS.get()) {
                // fade out slowly: the face darkens, the body turns ghostly for the last moments, then he is gone
                if (!mob.isFading()) { mob.setFading(true); fadeLeft = FADE_TICKS; }
                if (fadeLeft == 18) mob.setCloaked(true);
                if (--fadeLeft <= 0) mob.discard();
            }
            return;
        }
        noTargetTicks = 0;
        if (rod.active() && berserk.active()) rod.reset();     // the Berserker fights unarmed
        if (blitz.active() && berserk.active()) blitz.reset();
        rod.tick(level);
        blitz.tick(level);
        if (mob.isFading()) { mob.setFading(false); mob.setCloaked(false); }   // someone came back: he is not leaving after all
        if (mob.tickCount % 5 == 0) {
            history.add(target.position());
            if (history.size() > 60) history.remove(0);
        }
        if (distractTicks > 0) {
            tickDistracted(level);
            return;
        }
        if (!awakened) {
            awakened = true;
            mob.audio().oneShot(SoundChannel.VOICE, ModSounds.AWAKEN.get(), 1.2F, 1.0F);
            com.wemmbudweller.sound.LibrarySounds.awaken(mob);
        }

        // Berserker Fury Mode (hit tracking while it is dormant, the whole second phase once it is active)
        if (berserk.active()) grudge.reset();      // top priority: the Berserker drops any mob grudge
        if (berserk.tick(level, target, tryingToReach())) return;

        // mob retaliation (Berserker has already had its turn above and returned; this pauses, never replaces, the player AI)
        boolean grudgeOwns = grudge.tick(level);
        LivingEntity grudgeTarget = grudgeOwns ? grudge.attackTarget(level) : null;
        flail.tick(level, mob, grudgeTarget != null ? grudgeTarget : target);
        if (flail.consumeCompleted() && state == DwellerState.HUNTING) spear.onActionCompleted();   // an attack finished: the weapon roll is due
        spear.tick(level, target, state == DwellerState.HUNTING && !flail.isActive() && distractTicks <= 0 && !rod.active() && !blitz.active() && !grudgeOwns);
        falseWemmbu.tick(level, mob, target, state == DwellerState.HUNTING);
        if (grudgeOwns) return;

        if (state != DwellerState.HUNTING && state != DwellerState.VANISHED) {
            stalkTicks++;
            int auto = WemmbuConfig.AUTO_HUNT_AFTER_TICKS.get();
            if (auto > 0 && stalkTicks >= auto && huntCooldown <= 0) {
                startHunt(level, target);
                return;
            }
        }

        switch (state) {
            case STALKING -> tickStalking(level, target);
            case HIDING -> tickHiding(level, target);
            case WATCHING -> tickWatching(level, target);
            case PERIPHERAL -> tickPeripheral(level, target);
            case VANISHED -> tickVanished(level, target);
            case HUNTING -> tickHunting(level, target);
        }
    }

    private void setState(DwellerState s) {
        if (s != DwellerState.HUNTING && berserk.active()) berserk.end((ServerLevel) mob.level());
        state = s;
        stateTicks = 0;
        mob.setDwellerState(s);
        if (s != DwellerState.HUNTING) { rod.reset(); blitz.reset(); spear.reset(); }
        if (s != DwellerState.HUNTING) {
            cloakTicks = 0;
            mob.setCloaked(false);
            mob.setGlowingTag(false);
        } else {
            updateEsp();
        }
    }

    // ================================================================ targets
    private boolean valid(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return false;
        return WemmbuConfig.TARGET_CREATIVE_PLAYERS.get() || !p.isCreative();
    }

    private ServerPlayer resolveTarget(ServerLevel level) {
        double range = WemmbuConfig.TRACK_RANGE.get();
        if (targetId != null && level.getPlayerByUUID(targetId) instanceof ServerPlayer cur && valid(cur)
                && mob.distanceToSqr(cur) < range * range * 2.5) {
            return cur;
        }
        ServerPlayer best = null;
        double bd = range * range;
        for (ServerPlayer p : level.players()) {
            if (!valid(p)) continue;
            double d = mob.distanceToSqr(p);
            if (d < bd) { bd = d; best = p; }
        }
        UUID newId = best == null ? null : best.getUUID();
        if (newId != null && !newId.equals(targetId)) { lookTicks = 0; gazeResolved = false; }
        targetId = newId;
        return best;
    }

    private EntityDimensions dims() { return mob.getType().getDimensions(); }
    private int stalkMin() { return WemmbuConfig.STALK_MIN_DISTANCE.get(); }
    private int stalkMax() { return Math.max(stalkMin() + 4, WemmbuConfig.STALK_MAX_DISTANCE.get()); }
    private double provoke() { return WemmbuConfig.PROVOKE_DISTANCE.get(); }

    // ============================================================== gaze/look
    private boolean observe(ServerPlayer p) {
        boolean v = PlayerSight.inView(p, mob, PlayerSight.COS_FOCUS);
        lookTicks = v ? lookTicks + 1 : Math.max(0, lookTicks - 2);
        if (lookTicks == 0) gazeResolved = false;
        return v;
    }

    /** Reacts to being stared at. @return true if the state changed and the caller should stop. */
    private boolean reactToGaze(ServerLevel level, ServerPlayer p, double dist) {
        int th = WemmbuConfig.LOOK_VANISH_TICKS.get();
        if (lookTicks < th || dist <= provoke() + 1) return false;
        if (lookTicks >= th * 5) { startHunt(level, p); return true; }
        if (!gazeResolved) {
            gazeResolved = true;
            if (rnd.nextDouble() < WemmbuConfig.LOOK_VANISH_CHANCE.get()) {
                vanish(level, 60 + rnd.nextInt(180), rnd.nextInt(3) == 0);
                return true;
            }
        }
        return false; // holds his ground and keeps staring back
    }

    private void watch(ServerPlayer p) {
        mob.getLookControl().setLookAt(p, 40.0F, 40.0F);
    }

    // ================================================================ stalking
    private void tickStalking(ServerLevel level, ServerPlayer p) {
        double dist = mob.distanceTo(p);
        observe(p);
        if (reactToGaze(level, p, dist)) return;
        if (dist < provoke() && PlayerSight.canSee(p, mob)) { startHunt(level, p); return; }
        if (applyStutter()) return;
        watch(p);
        if (--repickIn <= 0) decideNext(level, p, dist);
        followGoal(level, p, dist);
    }

    private boolean applyStutter() {
        if (stutter > 0) {
            stutter--;
            mob.getNavigation().stop();
            return true;
        }
        if (rnd.nextInt(160) == 0) {
            stutter = 6 + rnd.nextInt(10);
            mob.setGlitchTicks(Math.min(stutter, 8));
        }
        return false;
    }

    private void decideNext(ServerLevel level, ServerPlayer p, double dist) {
        repickIn = 100 + rnd.nextInt(120);
        goal = null;
        goalKind = GoalKind.NONE;
        int roll = rnd.nextInt(100);

        if (peripheralCooldown <= 0 && roll < 16 && dist < 48 && enterPeripheral(level, p)) return;

        if (roll < 55) {
            Optional<Vec3> s = DwellerSpots.findHiddenSpot(level, dims(), mob.position(), p, stalkMin(), stalkMax(), 14);
            if (s.isPresent()) { goal = s.get(); goalKind = GoalKind.HIDE; return; }
        }
        if (roll < 80) {
            Optional<Vec3> s = DwellerSpots.findWatchSpot(level, dims(), mob.position(), p, stalkMax() * 0.8, stalkMax() + 10, 12);
            if (s.isPresent()) { goal = s.get(); goalKind = GoalKind.WATCH; return; }
        }
        Vec3 back = p.getLookAngle().multiply(1, 0, 1);
        back = back.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : back.normalize();
        double d = (stalkMin() + stalkMax()) * 0.5;
        Optional<Vec3> s = DwellerSpots.findStandable(level, dims(), p.getX() - back.x * d, p.getZ() - back.z * d, p.getY());
        if (s.isPresent()) { goal = s.get(); goalKind = GoalKind.TRAIL; }
    }

    private void followGoal(ServerLevel level, ServerPlayer p, double dist) {
        if (goal == null) {
            if (dist < stalkMin() * 0.8) {
                Vec3 away = mob.position().subtract(p.position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize().scale(8);
                Vec3 to = mob.position().add(away);
                mob.getNavigation().moveTo(to.x, to.y, to.z, 1.0D);
            } else if (mob.getNavigation().isDone()) {
                mob.getNavigation().stop();
            }
            return;
        }
        if (goal.distanceTo(p.position()) < stalkMin() * 0.6) { goal = null; repickIn = 0; return; }
        double gd = mob.position().distanceTo(goal);
        if (gd < 2.0) { arrive(p); return; }

        if (mob.tickCount % 10 == 0 || mob.getNavigation().isDone()) {
            mob.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.0D);
        }
        stuckTicks = mob.getNavigation().isDone() && gd > 3 ? stuckTicks + 1 : 0;
        if (stuckTicks > 30) {
            // cannot path there: hop silently, but only while the player cannot see him
            if (!PlayerSight.canSee(p, mob) || mob.distanceTo(p) > 40) {
                teleport.blinkTo(level, mob, goal, false);
                arrive(p);
            } else if (stuckTicks > 200) {
                goal = null; repickIn = 0; stuckTicks = 0;
            }
        }
    }

    private void arrive(ServerPlayer p) {
        stuckTicks = 0;
        mob.getNavigation().stop();
        GoalKind k = goalKind;
        goal = null;
        goalKind = GoalKind.NONE;
        switch (k) {
            case HIDE -> { hideFor = 120 + rnd.nextInt(300); setState(DwellerState.HIDING); }
            case WATCH -> { watchFor = 160 + rnd.nextInt(300); setState(DwellerState.WATCHING); }
            default -> { }
        }
        mob.faceTowards(p);
    }

    // =================================================== stationary performances
    private void tickHiding(ServerLevel level, ServerPlayer p) {
        double dist = mob.distanceTo(p);
        observe(p);
        mob.getNavigation().stop();
        watch(p);
        if (reactToGaze(level, p, dist)) return;
        if (dist < provoke() && PlayerSight.canSee(p, mob)) { startHunt(level, p); return; }
        if (tryAmbush(level, p, dist)) return;
        if (dist < stalkMin() * 0.7) {
            if (rnd.nextBoolean()) vanish(level, 40 + rnd.nextInt(120), false);
            else { setState(DwellerState.STALKING); repickIn = 0; }
            return;
        }
        if (--hideFor <= 0) { setState(DwellerState.STALKING); repickIn = 0; }
    }

    private void tickWatching(ServerLevel level, ServerPlayer p) {
        double dist = mob.distanceTo(p);
        observe(p);
        mob.getNavigation().stop();
        watch(p);
        if (reactToGaze(level, p, dist)) return;
        if (dist < provoke() && PlayerSight.canSee(p, mob)) { startHunt(level, p); return; }
        if (tryAmbush(level, p, dist)) return;
        if (dist < stalkMin() * 0.8 || --watchFor <= 0) {
            vanish(level, 80 + rnd.nextInt(200), false);
        }
    }

    private boolean enterPeripheral(ServerLevel level, ServerPlayer p) {
        Optional<Vec3> s = DwellerSpots.findPeripheralSpot(level, dims(), p, 12, 24, 12);
        if (s.isEmpty()) return false;
        teleport.blinkTo(level, mob, s.get(), false);
        mob.faceTowards(p);
        peripheralFor = 80 + rnd.nextInt(100);
        focusTicks = 0;
        int lo = WemmbuConfig.PERIPHERAL_MIN_INTERVAL.get(), hi = Math.max(lo, WemmbuConfig.PERIPHERAL_MAX_INTERVAL.get());
        peripheralCooldown = Mth.randomBetweenInclusive(rnd, lo, hi);
        setState(DwellerState.PERIPHERAL);
        return true;
    }

    private void tickPeripheral(ServerLevel level, ServerPlayer p) {
        mob.getNavigation().stop();
        watch(p);
        double dist = mob.distanceTo(p);
        boolean focused = PlayerSight.inView(p, mob, 0.90);
        focusTicks = focused ? focusTicks + 1 : 0;
        if (dist < provoke() && PlayerSight.canSee(p, mob)) { startHunt(level, p); return; }
        if (focusTicks >= 4 || --peripheralFor <= 0) {
            vanish(level, 100 + rnd.nextInt(240), false); // silent: he was simply never there
        }
    }

    // ================================================================ vanishing
    public void vanish(ServerLevel level, int ticks, boolean fx) {
        berserk.end(level);
        flail.cancel(mob);
        mob.getNavigation().stop();
        mob.audio().stopAll();   // every looping lane fades out instead of being cut
        if (fx) {
            mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.VANISH.get(), 1.0F, 0.8F + rnd.nextFloat() * 0.4F);
            com.wemmbudweller.sound.LibrarySounds.warp(mob);
            level.sendParticles(ParticleTypes.SQUID_INK, mob.getX(), mob.getY() + 1.4, mob.getZ(), 30, 0.3, 1.2, 0.3, 0.03);
        }
        mob.setVanished(true);
        vanishFor = ticks;
        reappearTries = 0;
        goal = null;
        goalKind = GoalKind.NONE;
        setState(DwellerState.VANISHED);
    }

    private void tickVanished(ServerLevel level, ServerPlayer p) {
        mob.getNavigation().stop();
        if (--vanishFor > 0) return;
        Optional<Vec3> s = Optional.empty();
        if (reappearTries < 3) {
            s = DwellerSpots.findHiddenSpot(level, dims(), mob.position(), p, stalkMin(), stalkMax(), 16);
            if (s.isEmpty()) s = DwellerSpots.findUnseenSpot(level, dims(), p, p.position(), stalkMin(), stalkMax(), 16);
        }
        if (s.isEmpty() && reappearTries >= 3) {
            s = DwellerSpots.findWatchSpot(level, dims(), mob.position(), p, stalkMax(), stalkMax() + 12, 16);
        }
        if (s.isEmpty()) { reappearTries++; vanishFor = 30; return; }
        Vec3 v = s.get();
        teleport.blinkTo(level, mob, v, false);
        mob.setVanished(false);
        mob.faceTowards(p);
        lookTicks = 0;
        gazeResolved = false;
        repickIn = 40 + rnd.nextInt(60);
        setState(DwellerState.STALKING);
    }

    // ==================================================================== hunt
    public void startHunt(ServerLevel level, ServerPlayer p) {
        if (state == DwellerState.HUNTING) return;
        if (mob.isVanished()) mob.setVanished(false);
        targetId = p.getUUID();
        huntTicks = 0;
        stalkTicks = 0;
        stutter = 0;
        pathFail = 0;
        goal = null;
        goalKind = GoalKind.NONE;
        mob.setHunting(true);
        mob.setTarget(p);
        mob.setGlitchTicks(24);
        setState(DwellerState.HUNTING);
        mob.audio().oneShot(SoundChannel.VOICE, ModSounds.HUNT_START.get(), 2.0F, 1.0F);
        com.wemmbudweller.sound.LibrarySounds.growl(mob);
        ModNetwork.sendTo(p, new GlitchPulsePacket(30, 1.0F));
    }

    private void tickHunting(ServerLevel level, ServerPlayer p) {
        huntTicks++;
        double dist = mob.distanceTo(p);
        mob.getLookControl().setLookAt(p, 60.0F, 60.0F);

        if (huntTicks > WemmbuConfig.HUNT_DURATION_TICKS.get() && dist > 8 && !flail.isActive() && !spear.locked() && mob.getSpearAway() == 0) { endHunt(level, p); return; }
        if (mob.isCloaked() && !spear.locked() && (flail.isActive() || --cloakTicks <= 0)) stopCloak();   // he reveals himself the moment he strikes
        mob.posture().holdForAttack(flail.isActive() || spear.locked() || rod.active() || blitz.active());
        if (flail.isActive() || spear.locked() || rod.active() || blitz.active()) return;
        BlockBreaker.tick(level, mob, p);

        if (stutter > 0) { stutter--; mob.getNavigation().stop(); return; }
        if (rnd.nextFloat() < 0.008F) {
            stutter = 5 + rnd.nextInt(8);
            mob.setGlitchTicks(stutter);
            mob.setTwitchTicks(stutter);
            return;
        }
        if (rod.tryStart(level, p)) return;      // the fishing rod: hook a player and reel them in (own chance and cooldown, see the fishingRod config)
        if (blitz.tryStart(level, p)) return;    // speed blitz: streak through the player (own chance and cooldown, see the speedBlitz config)
        if (tickAbilities(level, p, dist)) return;
        if (dist > 10 && teleport.ready() && rnd.nextDouble() < WemmbuConfig.HUNT_BLINK_CHANCE.get()) {
            if (teleport.teleportNear(level, mob, p, 4, 8, true)) return;
        }
        boolean sees = mob.hasLineOfSight(p);
        if (spear.holding()) {
            // a spear is in his hand (or was thrown): the flail stays put, the spear controller chooses the moves
            if (sees && spear.tryAttack(level, p, dist, true)) return;
        } else if (flail.ready() && sees) {
            AttackType pick = pickAttack(dist);
            if (pick != null) {
                mob.faceTowards(p);
                flail.start(mob, pick, false);
                return;
            }
        }
        if (mob.tickCount % 4 == 0 || mob.getNavigation().isDone()) mob.getNavigation().moveTo(p, 1.0D);

        if (mob.getNavigation().isDone() && dist > 6 && !mob.posture().busy()) {
            // (not counted while he is folding down for a low gap: the posture controller halts him on purpose then)
            if (++pathFail > 40 && teleport.ready()) {
                teleport.teleportNear(level, mob, p, 5, 9, true);
                pathFail = 0;
            }
        } else {
            pathFail = 0;
        }
    }

    /**
     * Close range: weighted forward / overhead / horizontal / combo. Mid range: occasional running attack. Only moves that
     * fit his current posture are in the draw (see {@link AttackType#allowedCrouched}): standing he has all of them, crouched he
     * lunges and jabs, in a deep crouch he adds the shoulder swing, crawling he only has the short low jab; if nothing from
     * the close-range draw fits he falls back to the lunge.
     */
    AttackType pickAttack(double dist) {
        float depth = mob.getPostureDepth();
        if (depth > 0.02F && !mob.posture().steady()) return null;   // no attacks while he is folding or unfolding
        if (dist < WemmbuConfig.FLAIL_REACH.get()) {
            AttackType[] types = {AttackType.FORWARD, AttackType.OVERHEAD, AttackType.HORIZONTAL, AttackType.COMBO};
            int[] weights = {WemmbuConfig.WEIGHT_FORWARD.get(), WemmbuConfig.WEIGHT_OVERHEAD.get(),
                    WemmbuConfig.WEIGHT_HORIZONTAL.get(), WemmbuConfig.WEIGHT_COMBO.get()};
            int total = 0;
            for (int i = 0; i < types.length; i++) {
                if (!types[i].allowedCrouched(depth)) weights[i] = 0;
                total += weights[i];
            }
            if (total <= 0) {
                if (depth <= 0.02F) return AttackType.FORWARD;
                // bent over: the jab if it fits, else the lunge from a little way off
                if (AttackType.FORWARD.allowedCrouched(depth)) return AttackType.FORWARD;
                return dist < 6 && AttackType.RUNNING.allowedCrouched(depth) ? AttackType.RUNNING : null;
            }
            AttackType v = pickVariantAttack(depth);
            if (v != null) return remember(v);
            int r = rnd.nextInt(total);
            for (int i = 0; i < types.length; i++) {
                if ((r -= weights[i]) < 0) return remember(types[i]);
            }
            return remember(AttackType.FORWARD);
        }
        // mid range: the lunging stab closes the gap in one sudden move
        if (WemmbuConfig.ANIM_VARIANTS.get() && depth <= 0.02F && dist >= WemmbuConfig.FLAIL_REACH.get() + 0.3D
                && dist <= WemmbuConfig.FLAIL_REACH.get() + 3.2D && lastAttackA != AttackType.LUNGE_STAB.id && rnd.nextFloat() < 0.04F) {
            return remember(AttackType.LUNGE_STAB);
        }
        boolean run = WemmbuConfig.RUNNING_ATTACK_ENABLED.get() && AttackType.RUNNING.allowedCrouched(depth);
        boolean leap = WemmbuConfig.LEAP_ENABLED.get() && AttackType.LEAP.allowedCrouched(depth);
        if ((run || leap) && dist >= WemmbuConfig.RUNNING_MIN_DISTANCE.get()
                && dist <= WemmbuConfig.RUNNING_MAX_DISTANCE.get() && rnd.nextFloat() < (depth > 0.02F ? 0.08F : 0.05F)) {
            if (leap && (!run || rnd.nextBoolean())) return AttackType.LEAP;
            return AttackType.RUNNING;
        }
        return null;
    }

    private int lastAttackA = -1, lastAttackB = -1;

    private AttackType remember(AttackType t) {
        lastAttackB = lastAttackA;
        lastAttackA = t.id;
        return t;
    }

    private static final AttackType[] VARIANT_ATTACKS = {AttackType.OVERHEAD_WHIRL, AttackType.REAPER_SWEEP, AttackType.HAMMER_DROP, AttackType.CROOKED_SWING,
            AttackType.TWO_HAND_SMASH, AttackType.DELAYED_WINDUP, AttackType.SNAP_STRIKE};
    private static final int[] VARIANT_WEIGHTS = {18, 14, 10, 14, 12, 12, 16};

    /**
     * The added attack variants (standing only): with the configured chance one of them is drawn, by weight, never the same as either of the
     * last two attacks. Returns null for "use the classic draw", which is also what happens when the feature is off.
     */
    private AttackType pickVariantAttack(float depth) {
        if (!WemmbuConfig.ANIM_VARIANTS.get() || depth > 0.02F) return null;
        if (rnd.nextInt(100) >= WemmbuConfig.VARIANT_ATTACK_CHANCE.get()) return null;
        int total = 0;
        int[] w = new int[VARIANT_ATTACKS.length];
        for (int i = 0; i < w.length; i++) {
            int id = VARIANT_ATTACKS[i].id;
            w[i] = id == lastAttackA || id == lastAttackB ? 0 : VARIANT_WEIGHTS[i];
            total += w[i];
        }
        if (total <= 0) return null;
        int r = rnd.nextInt(total);
        for (int i = 0; i < w.length; i++) if ((r -= w[i]) < 0) return VARIANT_ATTACKS[i];
        return null;
    }

    /** Stalking ambush: a hidden/watching Dweller rushes a player whose back is turned. */
    private boolean tryAmbush(ServerLevel level, ServerPlayer p, double dist) {
        if (!WemmbuConfig.AMBUSH_ENABLED.get() || dist > 14 || dist < 6 || huntCooldown > 0) return false;
        if (!AttackType.AMBUSH.allowedCrouched(mob.getPostureDepth())) return false;   // no rush while he is folding or too low for it
        if (PlayerSight.canSee(p, mob) || rnd.nextDouble() >= WemmbuConfig.AMBUSH_CHANCE.get()) return false;
        startHunt(level, p);
        mob.faceTowards(p);
        flail.start(mob, AttackType.AMBUSH, true);
        return true;
    }

    public void endHunt(ServerLevel level, ServerPlayer p) {
        berserk.end(level);
        mob.setHunting(false);
        mob.setTarget(null);
        flail.cancel(mob);
        huntCooldown = WemmbuConfig.HUNT_COOLDOWN_TICKS.get();
        stalkTicks = 0;
        vanish(level, 100 + rnd.nextInt(200), true);
    }

    /** Called from the entity when it takes damage. */
    public void onHurt(ServerLevel level, Entity attacker) {
        if (attacker instanceof LivingEntity mobAttacker && !(attacker instanceof net.minecraft.world.entity.player.Player)) {
            grudge.onAttacked(level, mobAttacker);       // its own 50 % roll; the player AI below is only for players
            return;
        }
        if (!(attacker instanceof ServerPlayer p) || !valid(p)) return;
        targetId = p.getUUID();
        if (mob.isCloaked()) stopCloak();
        if (berserk.active()) return;   // enraged: no teleport flinch, nothing to start
        if (state != DwellerState.HUNTING) {
            if (WemmbuConfig.HUNT_ON_HURT.get()) startHunt(level, p);
        } else if (rnd.nextFloat() < 0.2F && teleport.ready() && !blitz.active() && !rod.active()) {
            teleport.teleportNear(level, mob, p, 3, 7, true);
        }
    }

    // ============================================================ command hooks
    public void forceHunt(ServerLevel level, ServerPlayer p) { startHunt(level, p); }

    public void calm(ServerLevel level) {
        berserk.end(level);
        mob.setHunting(false);
        mob.setTarget(null);
        flail.cancel(mob);
        huntCooldown = WemmbuConfig.HUNT_COOLDOWN_TICKS.get();
        stalkTicks = 0;
        if (mob.isVanished()) mob.setVanished(false);
        setState(DwellerState.STALKING);
        repickIn = 20;
    }

    // ============================================================ special abilities
    private void updateEsp() {
        mob.setGlowingTag(WemmbuConfig.ESP_ENABLED.get() && !mob.isCloaked() && state == DwellerState.HUNTING);
    }

    private void startCloak() {
        mob.setCloaked(true);
        cloakTicks = 200 + rnd.nextInt(200);
        updateEsp();
        mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.VANISH.get(), 0.6F, 1.3F);
        com.wemmbudweller.sound.LibrarySounds.warp(mob);
    }

    /** A mob grudge shows himself: no invisibility while he fights it. */
    void revealForGrudge() { if (mob.isCloaked()) stopCloak(); }

    private void stopCloak() {
        cloakTicks = 0;
        mob.setCloaked(false);
        updateEsp();
    }

    /** Rolls for one of the special hunt abilities. @return true if one started (so the caller skips moving this tick). */
    private boolean tickAbilities(ServerLevel level, ServerPlayer p, double dist) {
        if (abilityCooldown > 0) { abilityCooldown--; return false; }
        if (rnd.nextFloat() > 0.012F) return false;
        boolean did = switch (rnd.nextInt(4)) {
            case 0 -> useAbility(level, p, "orbital", dist);
            case 1 -> useAbility(level, p, "bomber", dist);
            case 2 -> useAbility(level, p, "timewarp", dist);
            default -> useAbility(level, p, "cloak", dist);
        };
        if (did) {
            abilityCooldown = WemmbuConfig.ABILITY_INTERVAL.get();
            spear.onActionCompleted();   // an ability was used: the weapon roll is due
        }
        return false;
    }

    private boolean useAbility(ServerLevel level, ServerPlayer p, String name, double dist) {
        switch (name) {
            case "orbital" -> {
                if (!WemmbuConfig.ORBITAL_ENABLED.get() || dist <= 9 || !mob.posture().isStanding()) return false;
                sky.startOrbital(level, mob, p);
                return true;
            }
            case "bomber" -> {
                if (!WemmbuConfig.BOMBER_ENABLED.get() || dist <= 12 || !mob.posture().isStanding()) return false;
                sky.startBomber(level, mob, p);
                return true;
            }
            case "timewarp" -> {
                return WemmbuConfig.TIMEWARP_ENABLED.get() && dist < 16 && timeWarp(level, p);
            }
            case "cloak" -> {
                if (!WemmbuConfig.INVISIBLE_ENABLED.get() || mob.isCloaked()) return false;
                startCloak();
                return true;
            }
            default -> { return false; }
        }
    }

    /** Pulls the player back to where they stood a few seconds ago. */
    private boolean timeWarp(ServerLevel level, ServerPlayer p) {
        int back = WemmbuConfig.TIMEWARP_SECONDS.get() * 4;
        if (history.size() <= back) return false;
        Vec3 old = history.get(history.size() - 1 - back);
        Vec3 now = p.position();
        if (old.distanceTo(now) < 3.0 || old.distanceTo(now) > 60.0) return false;
        if (!level.noCollision(p, p.getBoundingBox().move(old.subtract(now)))) return false;
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, now.x, now.y + 1.0, now.z, 50, 0.4, 0.8, 0.4, 0.1);
        level.playSound(null, now.x, now.y, now.z, ModSounds.TELEPORT.get(), SoundSource.HOSTILE, 1.5F, 0.5F);
        com.wemmbudweller.sound.LibrarySounds.warpAt(level, now.x, now.y, now.z);
        p.teleportTo(level, old.x, old.y, old.z, p.getYRot(), p.getXRot());
        p.fallDistance = 0;
        p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, false));
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, old.x, old.y + 1.0, old.z, 50, 0.4, 0.8, 0.4, 0.1);
        level.playSound(null, old.x, old.y, old.z, ModSounds.TELEPORT.get(), SoundSource.HOSTILE, 1.5F, 0.5F);
        ModNetwork.sendTo(p, new GlitchPulsePacket(24, 1.0F));
        history.clear();
        return true;
    }

    /** Egg bait: he stops hunting and wanders over to inspect the egg. */
    public void distract(ServerLevel level, Vec3 at) {
        if (mob.isVanished() || !mob.isAlive() || berserk.active()) return;   // an enraged Dweller ignores bait
        distractTicks = WemmbuConfig.EGG_BAIT_TICKS.get();
        distractPos = at;
        flail.cancel(mob);
        stopCloak();
    }

    private void tickDistracted(ServerLevel level) {
        distractTicks--;
        flail.cancel(mob);
        mob.getLookControl().setLookAt(distractPos.x, distractPos.y, distractPos.z);
        if (mob.position().distanceTo(distractPos) > 2.5) mob.getNavigation().moveTo(distractPos.x, distractPos.y, distractPos.z, 0.8D);
        else mob.getNavigation().stop();
        if (mob.tickCount % 10 == 0) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, mob.getX(), mob.getY() + 3.0, mob.getZ(), 2, 0.3, 0.2, 0.3, 0.0);
    }

    /** Command hook. @return a message for the caller. */
    public String forceAbility(ServerLevel level, ServerPlayer p, String name) {
        berserk.end(level);
        double dist = mob.distanceTo(p);
        switch (name) {
            case "doppelganger" -> {
                return falseWemmbu.spawnFor(level, mob, p, true) ? "A doppelganger appears." : "No suitable spot (or one already exists).";
            }
            case "orbital", "bomber", "timewarp", "cloak" -> {
                if (name.equals("cloak") && mob.isCloaked()) { stopCloak(); return "Cloak off."; }
                if (state != DwellerState.HUNTING && !name.equals("timewarp")) startHunt(level, p);
                boolean ok = switch (name) {
                    case "orbital" -> { if (!WemmbuConfig.ORBITAL_ENABLED.get()) yield false; sky.startOrbital(level, mob, p); yield true; }
                    case "bomber" -> { if (!WemmbuConfig.BOMBER_ENABLED.get()) yield false; sky.startBomber(level, mob, p); yield true; }
                    case "timewarp" -> timeWarp(level, p);
                    default -> { startCloak(); yield true; }
                };
                return ok ? "Ability: " + name : (name.equals("timewarp") ? "Time warp needs a few seconds of movement history first." : "Disabled in the config.");
            }
            default -> { return "Unknown ability."; }
        }
    }

    /** Command hook: switch weapon now (0 flail, 1 diamond, 2 netherite). */
    public String forceWeapon(ServerLevel level, ServerPlayer p, int weapon) {
        berserk.end(level);
        if (state != DwellerState.HUNTING) startHunt(level, p);
        if (weapon == 0) {
            if (mob.getWeapon() == 0) return "Already holding the flail.";
            return spear.force(level, 0, p) ? "Back to the flail." : "He is busy right now, try again in a second.";
        }
        return spear.force(level, weapon, p) ? "Switching weapon." : "He is busy right now, try again in a second.";
    }

    public String forceSpearMove(ServerLevel level, ServerPlayer p, com.wemmbudweller.entity.ability.SpearMove m) {
        berserk.end(level);
        if (state != DwellerState.HUNTING) startHunt(level, p);
        return spear.forceMove(level, p, m);
    }

    /** Command hook: start a speed blitz at the player now. */
    public String forceBlitz(ServerLevel level, ServerPlayer p) {
        berserk.end(level);
        if (state != DwellerState.HUNTING) startHunt(level, p);
        if (flail.isActive() || spear.locked() || rod.active()) return "He is busy right now, try again in a second.";
        return blitz.force(level, p);
    }

    /** Command hook: conjure the fishing rod and cast at the player now. */
    public String forceRod(ServerLevel level, ServerPlayer p) {
        berserk.end(level);
        if (state != DwellerState.HUNTING) startHunt(level, p);
        if (flail.isActive() || spear.locked()) return "He is busy right now, try again in a second.";
        return rod.force(level, p);
    }

    public void forceAttack(ServerLevel level, ServerPlayer p, AttackType type) {
        berserk.end(level);
        if (state != DwellerState.HUNTING) startHunt(level, p);
        flail.cancel(mob);
        mob.faceTowards(p);
        flail.start(mob, type, true);
    }

    /** Command hook: grudge against the nearest non-player living entity (retaliation = the intense version). */
    public String forceGrudge(ServerLevel level, ServerPlayer p, boolean retaliation) {
        LivingEntity best = null;
        double bd = 24.0 * 24.0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(24.0), e -> e != mob && !(e instanceof net.minecraft.world.entity.player.Player) && e.isAlive())) {
            double d = mob.distanceToSqr(e);
            if (d < bd) { bd = d; best = e; }
        }
        if (best == null) return "No mob within 24 blocks.";
        return grudge.force(level, best, retaliation);
    }

    public boolean forceFalseWemmbu(ServerLevel level, ServerPlayer p) { return falseWemmbu.spawnFor(level, mob, p); }

    public String describe() {
        return rod.describe() + " | " + blitz.describe() + " | " + grudge.describe() + " | weapon=" + mob.getWeapon() + " away=" + mob.getSpearAway() + " frenzy=" + mob.isFrenzy() + " state=" + state + " stateTicks=" + stateTicks + " stalkTicks=" + stalkTicks + " huntCooldown=" + huntCooldown
                + " lookTicks=" + lookTicks + " target=" + targetId + " | " + berserk.describe();
    }

    // ===================================================================== save
    public void save(CompoundTag tag) {
        tag.putInt("StalkTicks", stalkTicks);
        tag.putInt("HuntCooldown", huntCooldown);
        tag.putBoolean("Awakened", awakened);
        if (targetId != null) tag.putUUID("DwellerTarget", targetId);
        berserk.save(tag);
    }

    public void load(CompoundTag tag) {
        stalkTicks = tag.getInt("StalkTicks");
        huntCooldown = tag.getInt("HuntCooldown");
        awakened = tag.getBoolean("Awakened");
        targetId = tag.hasUUID("DwellerTarget") ? tag.getUUID("DwellerTarget") : null;
        berserk.load(tag);
        state = DwellerState.STALKING;
    }
}
