package com.wemmbudweller.entity.ai;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.DwellerState;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.ability.AttackType;
import com.wemmbudweller.entity.ability.FalseWemmbuAbility;
import com.wemmbudweller.entity.ability.FlailAttack;
import com.wemmbudweller.entity.ability.RealityDistortion;
import com.wemmbudweller.entity.ability.TeleportAbility;
import com.wemmbudweller.network.GlitchPulsePacket;
import com.wemmbudweller.network.ModNetwork;
import com.wemmbudweller.registry.ModSounds;
import com.wemmbudweller.sound.SoundChannel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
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

    private DwellerState state = DwellerState.STALKING;
    private GoalKind goalKind = GoalKind.NONE;
    private Vec3 goal;
    private UUID targetId;

    private int stateTicks, repickIn = 40, lookTicks, stalkTicks, huntTicks, huntCooldown, vanishFor;
    private int noTargetTicks, stutter, stuckTicks, hideFor, watchFor, peripheralFor, peripheralCooldown = 400;
    private int focusTicks, reappearTries, pathFail;
    private boolean gazeResolved, awakened;

    public DwellerBrain(WemmbuDwellerEntity mob) {
        this.mob = mob;
        this.rnd = mob.getRandom();
    }

    public DwellerState state() { return state; }

    // =================================================================== tick
    public void tick(ServerLevel level) {
        stateTicks++;
        if (huntCooldown > 0) huntCooldown--;
        if (peripheralCooldown > 0) peripheralCooldown--;
        teleport.tick();

        ServerPlayer target = resolveTarget(level);
        distortion.tick(level, mob, target, state);

        if (target == null) {
            flail.cancel(mob);
            mob.getNavigation().stop();
            if (state == DwellerState.HUNTING) { mob.setHunting(false); setState(DwellerState.STALKING); }
            if (++noTargetTicks > WemmbuConfig.NO_TARGET_DESPAWN_TICKS.get()) mob.discard();
            return;
        }
        noTargetTicks = 0;
        if (!awakened) {
            awakened = true;
            mob.audio().oneShot(SoundChannel.VOICE, ModSounds.AWAKEN.get(), 1.2F, 1.0F);
        }

        flail.tick(level, mob, target);
        falseWemmbu.tick(level, mob, target, state == DwellerState.HUNTING);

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
        state = s;
        stateTicks = 0;
        mob.setDwellerState(s);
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
        flail.cancel(mob);
        mob.getNavigation().stop();
        mob.audio().stopAll();   // every looping lane fades out instead of being cut
        if (fx) {
            mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.VANISH.get(), 1.0F, 0.8F + rnd.nextFloat() * 0.4F);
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
        ModNetwork.sendTo(p, new GlitchPulsePacket(30, 1.0F));
    }

    private void tickHunting(ServerLevel level, ServerPlayer p) {
        huntTicks++;
        double dist = mob.distanceTo(p);
        mob.getLookControl().setLookAt(p, 60.0F, 60.0F);

        if (huntTicks > WemmbuConfig.HUNT_DURATION_TICKS.get() && dist > 8 && !flail.isActive()) { endHunt(level, p); return; }
        if (flail.isActive()) return;

        if (stutter > 0) { stutter--; mob.getNavigation().stop(); return; }
        if (rnd.nextFloat() < 0.008F) {
            stutter = 5 + rnd.nextInt(8);
            mob.setGlitchTicks(stutter);
            mob.setTwitchTicks(stutter);
            return;
        }
        if (dist > 10 && teleport.ready() && rnd.nextDouble() < WemmbuConfig.HUNT_BLINK_CHANCE.get()) {
            if (teleport.teleportNear(level, mob, p, 4, 8, true)) return;
        }
        boolean sees = mob.hasLineOfSight(p);
        if (flail.ready() && sees) {
            AttackType pick = pickAttack(dist);
            if (pick != null) {
                mob.faceTowards(p);
                flail.start(mob, pick, false);
                return;
            }
        }
        if (mob.tickCount % 4 == 0 || mob.getNavigation().isDone()) mob.getNavigation().moveTo(p, 1.0D);

        if (mob.getNavigation().isDone() && dist > 6) {
            if (++pathFail > 40 && teleport.ready()) {
                teleport.teleportNear(level, mob, p, 5, 9, true);
                pathFail = 0;
            }
        } else {
            pathFail = 0;
        }
    }

    /** Close range: weighted forward / overhead / horizontal / combo. Mid range: occasional running attack. */
    private AttackType pickAttack(double dist) {
        if (dist < WemmbuConfig.FLAIL_REACH.get()) {
            int wf = WemmbuConfig.WEIGHT_FORWARD.get(), wo = WemmbuConfig.WEIGHT_OVERHEAD.get(),
                    wh = WemmbuConfig.WEIGHT_HORIZONTAL.get(), wc = WemmbuConfig.WEIGHT_COMBO.get();
            int total = wf + wo + wh + wc;
            if (total <= 0) return AttackType.FORWARD;
            int r = rnd.nextInt(total);
            if ((r -= wf) < 0) return AttackType.FORWARD;
            if ((r -= wo) < 0) return AttackType.OVERHEAD;
            if ((r -= wh) < 0) return AttackType.HORIZONTAL;
            return AttackType.COMBO;
        }
        if (WemmbuConfig.RUNNING_ATTACK_ENABLED.get() && dist >= WemmbuConfig.RUNNING_MIN_DISTANCE.get()
                && dist <= WemmbuConfig.RUNNING_MAX_DISTANCE.get() && rnd.nextFloat() < 0.05F) {
            return AttackType.RUNNING;
        }
        return null;
    }

    /** Stalking ambush: a hidden/watching Dweller rushes a player whose back is turned. */
    private boolean tryAmbush(ServerLevel level, ServerPlayer p, double dist) {
        if (!WemmbuConfig.AMBUSH_ENABLED.get() || dist > 14 || dist < 6 || huntCooldown > 0) return false;
        if (PlayerSight.canSee(p, mob) || rnd.nextDouble() >= WemmbuConfig.AMBUSH_CHANCE.get()) return false;
        startHunt(level, p);
        mob.faceTowards(p);
        flail.start(mob, AttackType.AMBUSH, true);
        return true;
    }

    public void endHunt(ServerLevel level, ServerPlayer p) {
        mob.setHunting(false);
        mob.setTarget(null);
        flail.cancel(mob);
        huntCooldown = WemmbuConfig.HUNT_COOLDOWN_TICKS.get();
        stalkTicks = 0;
        vanish(level, 100 + rnd.nextInt(200), true);
    }

    /** Called from the entity when it takes damage. */
    public void onHurt(ServerLevel level, Entity attacker) {
        if (!(attacker instanceof ServerPlayer p) || !valid(p)) return;
        targetId = p.getUUID();
        if (state != DwellerState.HUNTING) {
            if (WemmbuConfig.HUNT_ON_HURT.get()) startHunt(level, p);
        } else if (rnd.nextFloat() < 0.2F && teleport.ready()) {
            teleport.teleportNear(level, mob, p, 3, 7, true);
        }
    }

    // ============================================================ command hooks
    public void forceHunt(ServerLevel level, ServerPlayer p) { startHunt(level, p); }

    public void calm(ServerLevel level) {
        mob.setHunting(false);
        mob.setTarget(null);
        flail.cancel(mob);
        huntCooldown = WemmbuConfig.HUNT_COOLDOWN_TICKS.get();
        stalkTicks = 0;
        if (mob.isVanished()) mob.setVanished(false);
        setState(DwellerState.STALKING);
        repickIn = 20;
    }

    public void forceAttack(ServerLevel level, ServerPlayer p, AttackType type) {
        if (state != DwellerState.HUNTING) startHunt(level, p);
        flail.cancel(mob);
        mob.faceTowards(p);
        flail.start(mob, type, true);
    }

    public boolean forceFalseWemmbu(ServerLevel level, ServerPlayer p) { return falseWemmbu.spawnFor(level, mob, p); }

    public String describe() {
        return "state=" + state + " stateTicks=" + stateTicks + " stalkTicks=" + stalkTicks + " huntCooldown=" + huntCooldown
                + " lookTicks=" + lookTicks + " target=" + targetId;
    }

    // ===================================================================== save
    public void save(CompoundTag tag) {
        tag.putInt("StalkTicks", stalkTicks);
        tag.putInt("HuntCooldown", huntCooldown);
        tag.putBoolean("Awakened", awakened);
        if (targetId != null) tag.putUUID("DwellerTarget", targetId);
    }

    public void load(CompoundTag tag) {
        stalkTicks = tag.getInt("StalkTicks");
        huntCooldown = tag.getInt("HuntCooldown");
        awakened = tag.getBoolean("Awakened");
        targetId = tag.hasUUID("DwellerTarget") ? tag.getUUID("DwellerTarget") : null;
        state = DwellerState.STALKING;
    }
}
