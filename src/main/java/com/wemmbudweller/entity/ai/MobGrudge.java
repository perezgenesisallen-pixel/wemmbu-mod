package com.wemmbudweller.entity.ai;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.DoppelgangerEntity;
import com.wemmbudweller.entity.DwellerState;
import com.wemmbudweller.entity.FalseWemmbuEntity;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.ability.AttackType;
import com.wemmbudweller.entity.ability.Weapon;
import com.wemmbudweller.entity.anim.AnimVariant;
import com.wemmbudweller.registry.ModSounds;
import com.wemmbudweller.sound.LibrarySounds;
import com.wemmbudweller.sound.SoundChannel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Mob retaliation. Priority (highest first): Berserker (this controller does nothing and lets go while it is active) > retaliation against a
 * mob that hurt him > proximity aggression > the normal player AI (which is only paused, never replaced: a grudge always ends by itself) > idle.
 * <p>
 * Every die is rolled on the server and only at a defined moment: the proximity chance once when a mob is first noticed inside the radius (then
 * not again for {@code rerollTicks}), the retaliation chance once per damaging hit. A grudge has a hard time limit, gives up when the mob
 * escapes or becomes invalid, and a per-mob counter locks a mob out after repeated grudges (no endless fight loops).
 */
public final class MobGrudge {
    public enum Kind { NONE, PROXIMITY, RETALIATION }
    private enum Phase { REACT, ATTACK }

    private final WemmbuDwellerEntity mob;
    private final DwellerBrain brain;

    private Kind kind = Kind.NONE;
    private Phase phase = Phase.REACT;
    private UUID targetId;
    private int age, reactTicks, unseen, stuck, afterCooldown;
    private float turnRate;
    private boolean roared;

    private UUID pendingId;
    private long pendingUntil;

    /** per mob: do not roll / retaliate before this game time (rolled, or a grudge just ended) */
    private final Map<UUID, Long> quietUntil = new HashMap<>();
    /** per attacker: last retaliation roll, a guard against several damage events in the same instant */
    private final Map<UUID, Long> lastHitRoll = new HashMap<>();
    /** per mob: grudge count in the current window and the lockout end */
    private final Map<UUID, int[]> counts = new HashMap<>();
    private final Map<UUID, Long> lockedUntil = new HashMap<>();

    public MobGrudge(WemmbuDwellerEntity mob, DwellerBrain brain) {
        this.mob = mob;
        this.brain = brain;
    }

    public boolean active() { return kind != Kind.NONE; }

    public Kind kind() { return kind; }

    public String describe() {
        return "grudge=" + kind + (kind == Kind.NONE ? "" : "/" + phase + " age=" + age + " target=" + targetId);
    }

    /** Forget everything that is running (death, removal, Berserker, losing every player). The memory of past rolls is kept. */
    public void reset() {
        kind = Kind.NONE;
        targetId = null;
        pendingId = null;
        age = 0;
    }

    // ------------------------------------------------------------------------------------------------ eligibility
    private static boolean ignoredType(Entity e) {
        if (e instanceof Player || e instanceof WemmbuDwellerEntity || e instanceof FalseWemmbuEntity || e instanceof DoppelgangerEntity || e instanceof ArmorStand) return true;
        String id = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
        return WemmbuConfig.GRUDGE_IGNORED.get().contains(id);
    }

    private boolean eligible(LivingEntity e) {
        return e != mob && e.isAlive() && !e.isRemoved() && !e.isSpectator() && !e.isInvulnerable() && !ignoredType(e) && e.level() == mob.level()
                && !e.isPassengerOfSameVehicle(mob);
    }

    /** He may start something new right now: nothing else of his is playing and he is not hidden/invisible. */
    private boolean free() {
        DwellerState st = brain.state();
        if (st != DwellerState.STALKING && st != DwellerState.HIDING && st != DwellerState.WATCHING && st != DwellerState.HUNTING) return false;
        return !mob.isVanished() && mob.getWeapon() == Weapon.FLAIL && mob.getSpearAway() == 0 && !brain.flail.isActive() && !brain.spear.locked()
                && !brain.rod.active() && mob.getAttackTick() < 0 && mob.posture().isStanding() && !mob.isBerserk();
    }

    private boolean lockedOut(UUID id, long now) {
        Long l = lockedUntil.get(id);
        return l != null && now < l;
    }

    // ------------------------------------------------------------------------------------------------ events
    /** He was damaged by {@code attacker} (a non-player living entity). Rolls the retaliation chance once for this hit. */
    public void onAttacked(ServerLevel level, LivingEntity attacker) {
        if (!WemmbuConfig.GRUDGE_ENABLED.get() || mob.isBerserk() || brain.berserk.active() || !eligible(attacker)) return;
        UUID id = attacker.getUUID();
        long now = level.getGameTime();
        if (kind != Kind.NONE && id.equals(targetId)) return;                       // already fighting it: nothing to roll
        Long last = lastHitRoll.get(id);
        if (last != null && now - last < 10) return;
        lastHitRoll.put(id, now);
        if (lockedOut(id, now)) return;
        if (level.random.nextInt(100) >= WemmbuConfig.GRUDGE_RETALIATION_CHANCE.get()) return;   // the RNG failed: he carries on as before
        pendingId = id;
        pendingUntil = now + 100;
        quietUntil.put(id, now + WemmbuConfig.GRUDGE_REROLL_TICKS.get());
        // switch at once when only a proximity grudge (or nothing) is running and he is not in the middle of a swing; otherwise tick() picks it up
        if (kind == Kind.PROXIMITY && !brain.flail.isActive()) end(level, false);
    }

    // ------------------------------------------------------------------------------------------------ per tick
    /**
     * Called once per brain tick, before the flail ticks. @return true while the grudge owns his behaviour this tick (the brain then skips its
     * normal hunting / stalking logic; the flail animation itself keeps ticking).
     */
    public boolean tick(ServerLevel level) {
        long now = level.getGameTime();
        if (afterCooldown > 0) afterCooldown--;
        if (!WemmbuConfig.GRUDGE_ENABLED.get() || brain.berserk.active() || mob.isBerserk()) {
            if (kind != Kind.NONE) end(level, false);
            pendingId = null;
            return false;
        }
        if (now % 100 == 0) prune(now);

        if (kind == Kind.NONE) {
            if (!free()) {
                if (pendingId != null && now > pendingUntil) pendingId = null;
                return false;
            }
            if (pendingId != null) {
                LivingEntity p = resolve(level, pendingId);
                UUID id = pendingId;
                pendingId = null;
                if (p != null && now <= pendingUntil && eligible(p) && mob.distanceTo(p) <= WemmbuConfig.GRUDGE_GIVE_UP_DISTANCE.get()) { begin(level, p, Kind.RETALIATION); }
                else return false;
            } else if (afterCooldown <= 0 && (mob.tickCount + mob.getId()) % 10 == 0) {
                scan(level, now);
            }
            if (kind == Kind.NONE) return false;
        } else if (pendingId != null && kind == Kind.PROXIMITY && !brain.flail.isActive()) {
            // a retaliation roll succeeded while a proximity grudge ran: retaliation has the higher priority
            LivingEntity p = resolve(level, pendingId);
            pendingId = null;
            if (p != null && eligible(p)) { end(level, false); if (free()) begin(level, p, Kind.RETALIATION); }
            if (kind == Kind.NONE) return false;
        }

        LivingEntity t = resolve(level, targetId);
        double dist = t == null ? 1.0E9 : mob.distanceTo(t);
        boolean sees = t != null && mob.hasLineOfSight(t);
        unseen = sees ? 0 : unseen + 1;
        age++;
        int max = WemmbuConfig.GRUDGE_MAX_TICKS.get();
        if (kind == Kind.RETALIATION) max += 100;
        if (t == null || !eligible(t) || dist > WemmbuConfig.GRUDGE_GIVE_UP_DISTANCE.get() || unseen > 60 || age > max || stuck > 50
                || (!brain.flail.isActive() && !free())) {
            end(level, t != null && !t.isAlive());
            return false;
        }

        Vec3 at = t.position().add(0, t.getBbHeight() * 0.7, 0);
        mob.getLookControl().setLookAt(t, 60.0F, 60.0F);
        if (phase == Phase.REACT) {
            mob.getNavigation().stop();
            Vec3 dm = mob.getDeltaMovement();
            mob.setDeltaMovement(0, dm.y, 0);
            int delay = kind == Kind.PROXIMITY ? 5 : 0;           // a proximity reaction first only notices; a retaliation snaps round at once
            if (age > delay) turn(t);
            if (age % 4 == 0) mob.animDirector().aimReaction(at);
            if (!roared && age >= 3) {
                roared = true;
                if (kind == Kind.RETALIATION) {
                    mob.audio().oneShot(SoundChannel.VOICE, ModSounds.HUNT_START.get(), 1.7F, 0.85F);
                    LibrarySounds.growl(mob);
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mob.getX(), mob.getY() + 2.6, mob.getZ(), 14, 0.35, 0.3, 0.35, 0.05);
                    level.sendParticles(ParticleTypes.SQUID_INK, mob.getX(), mob.getY() + 1.6, mob.getZ(), 12, 0.4, 0.8, 0.4, 0.03);
                } else {
                    mob.audio().oneShot(SoundChannel.VOICE, ModSounds.ATTACK_WARNING.get(), 1.0F, 0.75F);
                }
            }
            if (age >= reactTicks && Math.abs(Mth.wrapDegrees(yawTo(t) - mob.getYRot())) < 25.0F) phase = Phase.ATTACK;
            return true;
        }

        // ATTACK: close in and use his normal flail attacks on the mob
        turn(t);
        mob.posture().holdForAttack(brain.flail.isActive());
        if (brain.flail.isActive()) return true;
        double reach = WemmbuConfig.FLAIL_REACH.get();
        if (brain.flail.ready() && sees) {
            AttackType pick = pickAttack(dist);
            if (pick != null) {
                mob.faceTowards(t);
                brain.flail.start(mob, pick, false);
                stuck = 0;
                return true;
            }
        }
        if (dist > reach * 0.7) {
            double speed = kind == Kind.RETALIATION ? 1.3D : 1.0D;
            if (mob.tickCount % 4 == 0 || mob.getNavigation().isDone()) mob.getNavigation().moveTo(t, speed);
            stuck = mob.getNavigation().isDone() && dist > 4.0 ? stuck + 1 : 0;
        } else {
            mob.getNavigation().stop();
        }
        return true;
    }

    /** The target the flail should track while a grudge attack is running (otherwise the player). */
    @Nullable
    public LivingEntity attackTarget(ServerLevel level) {
        return kind != Kind.NONE && phase == Phase.ATTACK ? resolve(level, targetId) : null;
    }

    // ------------------------------------------------------------------------------------------------ internals
    private AttackType pickAttack(double dist) {
        if (dist < WemmbuConfig.FLAIL_REACH.get()) {
            if (kind == Kind.RETALIATION) {
                AttackType[] heavy = {AttackType.OVERHEAD, AttackType.HORIZONTAL, AttackType.COMBO};      // retaliation always opens with a heavy move
                return heavy[mob.getRandom().nextInt(heavy.length)];
            }
            return brain.pickAttack(dist);
        }
        if (kind == Kind.RETALIATION && WemmbuConfig.RUNNING_ATTACK_ENABLED.get() && dist >= WemmbuConfig.RUNNING_MIN_DISTANCE.get()
                && dist <= WemmbuConfig.RUNNING_MAX_DISTANCE.get() && AttackType.RUNNING.allowedCrouched(mob.getPostureDepth())) return AttackType.RUNNING;
        return brain.pickAttack(dist);
    }

    private float yawTo(Entity t) {
        return (float) (Mth.atan2(t.getZ() - mob.getZ(), t.getX() - mob.getX()) * Mth.RAD_TO_DEG) - 90.0F;
    }

    /** Smooth turn toward the mob (a limited rate per tick: no snapping). */
    private void turn(Entity t) {
        float yaw = Mth.approachDegrees(mob.getYRot(), yawTo(t), turnRate);
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
    }

    @Nullable
    private LivingEntity resolve(ServerLevel level, @Nullable UUID id) {
        if (id == null) return null;
        return level.getEntity(id) instanceof LivingEntity le ? le : null;
    }

    private void scan(ServerLevel level, long now) {
        double r = WemmbuConfig.GRUDGE_RADIUS.get();
        AABB box = mob.getBoundingBox().inflate(r, Math.min(r, 3.0), r);
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, this::eligible)) {
            double d = mob.distanceTo(e);
            if (d > r) continue;
            UUID id = e.getUUID();
            Long q = quietUntil.get(id);
            if (q != null && now < q) continue;                       // already rolled for this mob (or it just had a grudge)
            if (lockedOut(id, now) || !mob.hasLineOfSight(e)) continue;
            // the dice: exactly one roll per mob per rerollTicks, whatever the outcome
            quietUntil.put(id, now + WemmbuConfig.GRUDGE_REROLL_TICKS.get());
            if (level.random.nextInt(100) >= WemmbuConfig.GRUDGE_PROXIMITY_CHANCE.get()) continue;
            if (d < bd) { bd = d; best = e; }
        }
        if (best != null) begin(level, best, Kind.PROXIMITY);
    }

    /** Command hook: start against {@code e} now, ignoring the dice. */
    public String force(ServerLevel level, LivingEntity e, boolean retaliation) {
        if (!eligible(e)) return "That entity cannot be a target.";
        if (brain.berserk.active()) return "He is berserk.";
        if (!free()) return "He is busy right now, try again in a second.";
        if (kind != Kind.NONE) end(level, false);
        begin(level, e, retaliation ? Kind.RETALIATION : Kind.PROXIMITY);
        return "Grudge started (" + kind + ").";
    }

    private void begin(ServerLevel level, LivingEntity t, Kind k) {
        kind = k;
        phase = Phase.REACT;
        targetId = t.getUUID();
        age = 0;
        unseen = 0;
        stuck = 0;
        roared = false;
        var rnd = mob.getRandom();
        reactTicks = k == Kind.RETALIATION ? 18 + rnd.nextInt(9) : 28 + rnd.nextInt(15);             // unpredictable timing
        turnRate = k == Kind.RETALIATION ? 22.0F + rnd.nextFloat() * 10.0F : 9.0F + rnd.nextFloat() * 8.0F;
        brain.revealForGrudge();
        mob.setGlitchTicks(k == Kind.RETALIATION ? 16 : 8);
        if (k == Kind.RETALIATION) mob.setTwitchTicks(10);
        mob.animDirector().playReaction(k == Kind.RETALIATION ? AnimVariant.REACT_RAGE : AnimVariant.REACT_ALERT, t.position().add(0, t.getBbHeight() * 0.7, 0));
        mob.getNavigation().stop();
    }

    private void end(ServerLevel level, boolean targetDied) {
        UUID id = targetId;
        Kind was = kind;
        kind = Kind.NONE;
        targetId = null;
        age = 0;
        phase = Phase.REACT;
        mob.getNavigation().stop();
        if (id == null) return;
        long now = level.getGameTime();
        quietUntil.put(id, now + WemmbuConfig.GRUDGE_REROLL_TICKS.get());
        afterCooldown = WemmbuConfig.GRUDGE_COOLDOWN.get();
        int[] c = counts.get(id);
        int window = WemmbuConfig.GRUDGE_LOCKOUT_TICKS.get();
        if (c == null || now - c[1] > window) { c = new int[]{0, (int) now}; counts.put(id, c); }
        c[0]++;
        if (c[0] >= WemmbuConfig.GRUDGE_MAX_PER_MOB.get() && !targetDied) {
            lockedUntil.put(id, now + window);
            counts.remove(id);
        }
        if (was != Kind.NONE) mob.setGlitchTicks(Math.max(mob.getGlitchTicks(), 4));
    }

    private void prune(long now) {
        quietUntil.values().removeIf(v -> now > v + 200);
        lastHitRoll.values().removeIf(v -> now - v > 200);
        lockedUntil.values().removeIf(v -> now > v);
        for (Iterator<Map.Entry<UUID, int[]>> it = counts.entrySet().iterator(); it.hasNext(); ) {
            if (now - it.next().getValue()[1] > WemmbuConfig.GRUDGE_LOCKOUT_TICKS.get()) it.remove();
        }
        if (quietUntil.size() > 256) quietUntil.clear();
    }

}
