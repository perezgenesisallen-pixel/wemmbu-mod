package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.DwellerSpearEntity;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.network.GlitchPulsePacket;
import com.wemmbudweller.network.ModNetwork;
import com.wemmbudweller.registry.ModEntities;
import com.wemmbudweller.registry.ModSounds;
import com.wemmbudweller.sound.SoundChannel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Server-side brain of the Diamond / Netherite spear system.
 *
 * Flow: a completed attack or ability sets {@code rollPending}. As soon as nothing is animating the controller makes
 * ONE roll ({@link Weapon#roll}: 10% diamond / 15% netherite / 75% nothing by default). A spear starts a 24 tick
 * switch animation (the weapon data flips at tick 12, when the flail has shrunk to nothing), is used for a few attacks,
 * and is then put away again. Moves reuse a flail {@link AttackType} as their full-body timeline.
 */
public final class SpearController {
    public static final int SWITCH_TICKS = 24, SWITCH_MID = 12;

    private final WemmbuDwellerEntity mob;

    @Nullable private SpearMove move;
    private int tick;
    private int switchTick = -1, switchTo;
    private int globalCd = 30;
    private final int[] moveCd = new int[SpearMove.values().length];
    @Nullable private SpearMove last, last2;
    private boolean rollPending;
    private int rollLock;
    private int usesLeft;
    private int frenzyLeft;
    @Nullable private UUID spearId;
    private int missingTicks;

    public SpearController(WemmbuDwellerEntity mob) { this.mob = mob; }

    // ------------------------------------------------------------------------------------------ queries
    /** A move or a weapon switch is animating: the body must stand still / not start anything else. */
    public boolean locked() { return move != null || switchTick >= 0; }

    /** A spear is (or is being) the weapon: the flail must not attack. */
    public boolean holding() { return isSpear(mob.getWeapon()) || (switchTick >= 0 && switchTo != Weapon.FLAIL); }

    /** The fishing rod (see {@link RodController}) is a weapon too, but the spear system never owns, rolls or puts it away. */
    private static boolean isSpear(int weapon) { return weapon == Weapon.DIAMOND || weapon == Weapon.NETHERITE; }

    public boolean frenzy() { return frenzyLeft > 0; }

    // ------------------------------------------------------------------------------------------ roll
    /** Call once when an attack or ability has completed. */
    public void onActionCompleted() {
        if (mob.getWeapon() == Weapon.FLAIL && WemmbuConfig.SPEARS_ENABLED.get()) rollPending = true;
    }

    private void doRoll(ServerLevel level, @Nullable LivingEntity target) {
        rollPending = false;
        int w = Weapon.roll(level.random.nextDouble(), WemmbuConfig.SPEAR_CHANCE_DIAMOND.get(), WemmbuConfig.SPEAR_CHANCE_NETHERITE.get());
        if (w != Weapon.FLAIL) startSwitch(level, w, target);
    }

    /** Command / test hook: switch right now, ignoring the dice and the lockout. */
    public boolean force(ServerLevel level, int weapon, @Nullable LivingEntity target) {
        if (locked() || mob.getSpearAway() != 0) return false;
        if (weapon == mob.getWeapon()) return true;
        startSwitch(level, weapon, target);
        return true;
    }

    private void startSwitch(ServerLevel level, int to, @Nullable LivingEntity target) {
        switchTo = to;
        switchTick = 0;
        mob.setWeaponSince(level.getGameTime());
        mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.WEAPON_SWITCH.get(), 1.4F, 0.9F + level.random.nextFloat() * 0.2F);
    }

    // ------------------------------------------------------------------------------------------ tick
    /** @param idleHunting hunting, and nothing else (flail, distraction) is animating */
    public void tick(ServerLevel level, @Nullable LivingEntity target, boolean idleHunting) {
        for (int i = 0; i < moveCd.length; i++) if (moveCd[i] > 0) moveCd[i]--;
        if (globalCd > 0) globalCd--;
        if (rollLock > 0) rollLock--;

        tickFrenzy(level, target);
        watchdog(level);

        if (switchTick >= 0) { tickSwitch(level, target); return; }
        if (move != null) { tickMove(level, target); return; }

        if (rollPending && idleHunting && mob.getWeapon() == Weapon.FLAIL && mob.getSpearAway() == 0) {
            if (rollLock > 0 || !WemmbuConfig.SPEARS_ENABLED.get()) rollPending = false;
            else doRoll(level, target);
            return;
        }
        // put the spear away once its uses (and the Netherite Hunt) are over
        if (idleHunting && isSpear(mob.getWeapon()) && mob.getSpearAway() == 0 && usesLeft <= 0 && frenzyLeft <= 0 && globalCd <= 0) {
            startSwitch(level, Weapon.FLAIL, target);
        }
    }

    private void tickSwitch(ServerLevel level, @Nullable LivingEntity target) {
        switchTick++;
        mob.getNavigation().stop();
        Vec3 dm = mob.getDeltaMovement();
        mob.setDeltaMovement(0, dm.y, 0);
        if (target != null) mob.getLookControl().setLookAt(target, 40.0F, 40.0F);
        Vec3 hand = handWorld(null, 0, switchTo == Weapon.FLAIL ? mob.getWeapon() : switchTo);
        int fxWeapon = switchTo == Weapon.FLAIL ? mob.getWeapon() : switchTo;
        if (switchTick % 2 == 0) {
            if (fxWeapon == Weapon.NETHERITE) level.sendParticles(SpearFx.VIOLET, hand.x, hand.y, hand.z, 4, 0.25, 0.25, 0.25, 0.0);
            else level.sendParticles(SpearFx.CYAN, hand.x, hand.y, hand.z, 4, 0.25, 0.25, 0.25, 0.0);
        }
        if (switchTick == SWITCH_MID) {
            int from = mob.getWeapon();
            mob.setWeapon(switchTo);
            if (switchTo == Weapon.FLAIL) {
                usesLeft = 0;
                rollLock = WemmbuConfig.SPEAR_ROLL_COOLDOWN.get();
                level.sendParticles(fxWeapon == Weapon.NETHERITE ? SpearFx.BLACK : SpearFx.PALE, hand.x, hand.y, hand.z, 14, 0.3, 0.3, 0.3, 0.02);
            } else {
                int lo = WemmbuConfig.SPEAR_USES_MIN.get(), hi = Math.max(lo, WemmbuConfig.SPEAR_USES_MAX.get());
                usesLeft = Mth.randomBetweenInclusive(level.random, lo, hi);
                boolean n = switchTo == Weapon.NETHERITE;
                mob.audio().oneShot(SoundChannel.EFFECT, n ? ModSounds.SPEAR_APPEAR_NETHERITE.get() : ModSounds.SPEAR_APPEAR_DIAMOND.get(), n ? 1.8F : 1.5F, 1.0F);
                if (n) {
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL, hand.x, hand.y, hand.z, 40, 0.4, 0.4, 0.4, 0.3);
                    level.sendParticles(ParticleTypes.SQUID_INK, hand.x, hand.y, hand.z, 25, 0.4, 0.4, 0.4, 0.05);
                    startFrenzy(level, target);
                } else {
                    level.sendParticles(ParticleTypes.END_ROD, hand.x, hand.y, hand.z, 30, 0.4, 0.4, 0.4, 0.12);
                    level.sendParticles(SpearFx.CYAN, hand.x, hand.y, hand.z, 20, 0.4, 0.4, 0.4, 0.0);
                    if (target instanceof ServerPlayer p) ModNetwork.sendTo(p, new GlitchPulsePacket(10, 0.6F));
                }
            }
            if (from == switchTo) usesLeft = Math.max(usesLeft, 1);
        }
        if (switchTick >= SWITCH_TICKS) {
            switchTick = -1;
            globalCd = Math.max(globalCd, 12);
        }
    }

    // ------------------------------------------------------------------------------------------ netherite hunt
    private void startFrenzy(ServerLevel level, @Nullable LivingEntity target) {
        int ticks = WemmbuConfig.NETHERITE_HUNT_TICKS.get();
        if (ticks <= 0) return;
        frenzyLeft = ticks;
        mob.setFrenzy(true);
        mob.audio().oneShot(SoundChannel.VOICE, ModSounds.NETHERITE_HUNT.get(), 2.2F, 1.0F);
        mob.setGlitchTicks(30);
        if (target instanceof ServerPlayer p) ModNetwork.sendTo(p, new GlitchPulsePacket(40, 1.0F));
        level.sendParticles(ParticleTypes.SQUID_INK, mob.getX(), mob.getY() + 1.8, mob.getZ(), 60, 0.5, 1.6, 0.5, 0.08);
        SpearFx.shockwave(level, mob.position(), Weapon.NETHERITE, 1.6F);
    }

    private void tickFrenzy(ServerLevel level, @Nullable LivingEntity target) {
        if (frenzyLeft <= 0) return;
        frenzyLeft--;
        if (mob.tickCount % 3 == 0) {
            level.sendParticles(SpearFx.BLACK, mob.getX(), mob.getY() + 1.8, mob.getZ(), 3, 0.5, 1.7, 0.5, 0.0);
            level.sendParticles(SpearFx.VIOLET, mob.getX(), mob.getY() + 2.2, mob.getZ(), 1, 0.45, 1.5, 0.45, 0.0);
        }
        if (mob.tickCount % 45 == 0) mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.SPEAR_ABILITY_NETHERITE.get(), 0.5F, 0.7F);
        if (frenzyLeft <= 0) {
            mob.setFrenzy(false);
            level.sendParticles(ParticleTypes.SQUID_INK, mob.getX(), mob.getY() + 1.8, mob.getZ(), 30, 0.5, 1.6, 0.5, 0.04);
        }
    }

    // ------------------------------------------------------------------------------------------ choosing a move
    private double reach() { return WemmbuConfig.SPEAR_REACH.get(); }

    /** @return true if a spear move started. */
    public boolean tryAttack(ServerLevel level, ServerPlayer p, double dist, boolean sees) {
        int w = mob.getWeapon();
        if (!isSpear(w) || locked() || mob.getSpearAway() != 0 || globalCd > 0 || !sees) return false;
        double r = reach();
        SpearMove best = null;
        double total = 0;
        double[] weights = new double[SpearMove.values().length];
        for (SpearMove m : SpearMove.values()) {
            if (m.weapon != w || moveCd[m.id] > 0) continue;
            if (!SpearMove.allowedCrouched(m, mob.getPostureDepth())) continue;
            double wt = switch (m) {
                case DIAMOND_THRUST -> dist <= r + 1.0 ? 5.0 : 0.0;
                case NETHERITE_IMPALE -> dist <= r + 1.0 ? 5.0 : 0.0;
                case DIAMOND_DASH -> dist >= 4.5 && dist <= 15 ? (dist < 8 ? 3.0 : 4.0) : 0.0;
                case SHADOW_DASH -> dist >= 5.0 && dist <= 17 ? (dist < 8 ? 3.0 : 4.0) : 0.0;
                case DIAMOND_THROW, NETHERITE_THROW -> dist >= 5.0 && dist <= 28 ? (dist < 9 ? 1.5 : 4.0) : 0.0;
            };
            if (m == last) wt *= 0.2;          // do not repeat the same move
            else if (m == last2) wt *= 0.55;
            weights[m.id] = wt;
            total += wt;
        }
        if (total <= 0) return false;
        double pick = level.random.nextDouble() * total;
        for (SpearMove m : SpearMove.values()) {
            if (weights[m.id] <= 0) continue;
            pick -= weights[m.id];
            if (pick <= 0) { best = m; break; }
        }
        if (best == null) return false;
        start(level, best, p);
        return true;
    }

    /** Command hook: starts a specific move (switching to the right spear first when needed). */
    public String forceMove(ServerLevel level, ServerPlayer p, SpearMove m) {
        if (locked()) return "He is busy right now, try again in a second.";
        if (mob.getWeapon() != m.weapon) {
            if (mob.getSpearAway() != 0) return "The spear is away, wait for it to return.";
            if (!force(level, m.weapon, p)) return "Could not switch weapons.";
            return "Switching weapon first - run the command again in about a second.";
        }
        if (mob.getSpearAway() != 0) return "The spear is away.";
        start(level, m, p);
        return "Spear move: " + m.name();
    }

    private void start(ServerLevel level, SpearMove m, ServerPlayer p) {
        move = m;
        tick = 0;
        mob.faceTowards(p);
        mob.setSpearMoveId(m.id);
        mob.setAttackType(m.body.id);
        mob.setAttackMissed(false);
        mob.setAttackTick(0);
        usesLeft = Math.max(usesLeft - 1, 0);
        last2 = last;
        last = m;
    }

    // ------------------------------------------------------------------------------------------ a move
    private void tickMove(ServerLevel level, @Nullable LivingEntity target) {
        SpearMove m = move;
        tick++;
        mob.setAttackTick(tick);
        mob.getNavigation().stop();
        int w = m.weapon;
        boolean net = w == Weapon.NETHERITE;
        int imp = m.impact();

        if (target != null && tick < imp - 2) trackYaw(target, m.isDash() ? 14.0F : 30.0F);
        double v = speed(m, tick);
        float yaw = mob.getYRot() * Mth.DEG_TO_RAD;
        Vec3 cur = mob.getDeltaMovement();
        mob.setDeltaMovement(-Mth.sin(yaw) * v, cur.y, Mth.cos(yaw) * v);

        if (tick == 1) {
            mob.audio().oneShot(SoundChannel.VOICE, ModSounds.ATTACK_WARNING.get(), net ? 1.8F : 1.5F, net ? 0.75F : 1.0F + level.random.nextFloat() * 0.1F);
            if (m == SpearMove.SHADOW_DASH) {
                mob.setCloaked(true);
                level.sendParticles(ParticleTypes.SQUID_INK, mob.getX(), mob.getY() + 1.8, mob.getZ(), 40, 0.4, 1.5, 0.4, 0.06);
            }
            if (m == SpearMove.DIAMOND_DASH || m == SpearMove.SHADOW_DASH) {
                mob.audio().oneShot(SoundChannel.EFFECT, net ? ModSounds.SPEAR_ABILITY_NETHERITE.get() : ModSounds.SPEAR_ABILITY_DIAMOND.get(), 1.5F, 1.0F);
            }
        }
        if (m == SpearMove.NETHERITE_IMPALE && tick == 4) mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.SPEAR_ABILITY_NETHERITE.get(), 1.6F, 0.8F);
        if (m == SpearMove.DIAMOND_THRUST && tick == 3) mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.SPEAR_ABILITY_DIAMOND.get(), 0.8F, 1.3F);
        if (m.isThrow() && tick == imp - 5) mob.audio().oneShot(SoundChannel.EFFECT, net ? ModSounds.SPEAR_ABILITY_NETHERITE.get() : ModSounds.SPEAR_ABILITY_DIAMOND.get(), 1.2F, 1.1F);
        int swing = imp - (m == SpearMove.NETHERITE_IMPALE ? 3 : 4);
        if (tick == swing && !m.isThrow()) mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.SPEAR_THRUST.get(), 1.7F, net ? 0.75F : 1.0F + level.random.nextFloat() * 0.15F);

        // trail on the real spear tip while it is moving fast
        if (!m.isThrow() && tick >= imp - 8 && tick <= imp + 2 && mob.getSpearAway() == 0) {
            Vec3 tip = tipWorld(m, tick);
            SpearFx.trail(level, tip, w);
        }
        if (m == SpearMove.SHADOW_DASH && tick % 2 == 0 && tick < imp) {
            level.sendParticles(SpearFx.BLACK, mob.getX(), mob.getY() + 1.6, mob.getZ(), 4, 0.35, 1.5, 0.35, 0.0);
        }

        if (tick == imp) {
            if (m.isThrow()) release(level, m, target);
            else strike(level, m);
            if (m == SpearMove.SHADOW_DASH) mob.setCloaked(false);
        }
        if (tick >= m.total()) finishMove(m);
    }

    private void finishMove(SpearMove m) {
        move = null;
        tick = 0;
        mob.setAttackTick(-1);
        mob.setSpearMoveId(-1);
        mob.setAttackMissed(false);
        if (mob.isCloaked() && m == SpearMove.SHADOW_DASH) mob.setCloaked(false);
        double scale = WemmbuConfig.SPEAR_COOLDOWN_SCALE.get() * (frenzyLeft > 0 ? 0.6 : 1.0);
        moveCd[m.id] = (int) (m.baseCooldown * scale);
        globalCd = (int) (WemmbuConfig.SPEAR_ATTACK_COOLDOWN.get() * (frenzyLeft > 0 ? 0.6 : 1.0));
        // a completed attack of any kind never rolls again while a spear is held
    }

    private void trackYaw(LivingEntity target, float rate) {
        double dx = target.getX() - mob.getX(), dz = target.getZ() - mob.getZ();
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float yaw = Mth.approachDegrees(mob.getYRot(), want, rate);
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
    }

    private double speed(SpearMove m, int t) {
        return switch (m) {
            case DIAMOND_THRUST -> t >= 6 && t <= 12 ? 0.30 : (t > 12 && t <= 17 ? 0.08 : 0.0);
            case DIAMOND_DASH -> t >= 1 && t <= 17 ? 0.52 : (t > 17 && t <= 28 ? 0.30 * (1.0 - (t - 17) / 11.0) : 0.0);
            case SHADOW_DASH -> t >= 2 && t <= 13 ? 0.80 : (t > 13 && t <= 22 ? 0.25 * (1.0 - (t - 13) / 9.0) : 0.0);
            case NETHERITE_IMPALE -> t >= 12 && t <= 24 ? 0.12 : 0.0;
            default -> 0.0;
        };
    }

    // ------------------------------------------------------------------------------------------ geometry (same maths as the client model)
    private Vec3 modelToWorld(double[] model) {
        double[] f = DwellerRig.toEntityFrame(model);
        float yaw = mob.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 left = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        return mob.position().add(left.scale(f[0])).add(fwd.scale(f[2])).add(0, f[1], 0);
    }

    private Vec3 handWorld(@Nullable SpearMove m, int t, int weapon) {
        int wp = weapon == Weapon.FLAIL ? Weapon.DIAMOND : weapon;
        DwellerMotion.Out o = DwellerMotion.spearPose(mob.tickCount, mob.getId(), m, wp, m == null ? -1 : t, 0.0F, mob.getPostureDepth());
        return modelToWorld(o.spearGrip);
    }

    private Vec3 tipWorld(SpearMove m, int t) {
        DwellerMotion.Out o = DwellerMotion.spearPose(mob.tickCount, mob.getId(), m, m.weapon, t, 0.0F, mob.getPostureDepth());
        return modelToWorld(o.spearTip);
    }

    // ------------------------------------------------------------------------------------------ hits
    private float multiplier(SpearMove m) {
        double base = m.weapon == Weapon.NETHERITE ? WemmbuConfig.SPEAR_DAMAGE_NETHERITE.get() : WemmbuConfig.SPEAR_DAMAGE_DIAMOND.get();
        double mv = switch (m) {
            case DIAMOND_THRUST -> 1.0;
            case DIAMOND_DASH -> 1.15;
            case NETHERITE_IMPALE -> 1.45;
            case SHADOW_DASH -> 1.2;
            default -> 1.0;
        };
        return (float) (base * mv);
    }

    private void strike(ServerLevel level, SpearMove m) {
        int w = m.weapon;
        float yaw = mob.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        double reach = reach() + (m.isDash() ? 0.8 : 0.0);
        Vec3 center = mob.position().add(fwd.scale(Math.min(reach - 0.5, 3.6)));
        boolean impale = m == SpearMove.NETHERITE_IMPALE;
        int hits = 0;
        AABB box = new AABB(mob.position(), mob.position()).inflate(reach + 1.0, 2.8, reach + 1.0);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != mob && e.isAlive() && !e.isSpectator() && !(e instanceof WemmbuDwellerEntity))) {
            Vec3 to = victim.position().subtract(mob.position());
            double flat = Math.sqrt(to.x * to.x + to.z * to.z);
            double dot = flat < 1.0E-4 ? 1.0 : (to.x * fwd.x + to.z * fwd.z) / flat;
            boolean in = flat <= reach && (flat < 1.2 || dot >= (impale ? 0.25 : 0.55));
            if (!in || Math.abs(to.y) > 2.8) continue;
            hits++;
            boolean blocked = victim.isBlocking();
            victim.hurt(level.damageSources().mobAttack(mob), WemmbuConfig.FLAIL_DAMAGE.get().floatValue() * multiplier(m));
            ShieldStun.roll(victim, blocked);
            double kb = WemmbuConfig.FLAIL_KNOCKBACK.get() * (impale ? 1.1 : 1.0) * (m.isDash() ? 1.2 : 1.0);
            victim.knockback(kb, mob.getX() - victim.getX(), mob.getZ() - victim.getZ());
            victim.hurtMarked = true;
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, impale ? 70 : 40, impale ? 2 : 1));
            if (level.random.nextFloat() < 0.05F) victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
            SpearFx.hitBurst(level, victim, w);
        }
        SpearFx.play(level, center, SpearFx.impactSound(w), impale ? 2.0F : 1.6F, 0.9F + level.random.nextFloat() * 0.2F);
        if (hits > 0 || impale) SpearFx.shockwave(level, center, w, impale ? 1.45F : 1.0F);   // "a successful impact makes a shockwave" (the impale always strikes the ground)
        else level.sendParticles(w == Weapon.NETHERITE ? SpearFx.VIOLET : SpearFx.CYAN, center.x, center.y + 0.5, center.z, 10, 0.4, 0.4, 0.4, 0.0);
        if (hits > 0 && w == Weapon.NETHERITE) mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.SPEAR_ABILITY_NETHERITE.get(), 1.0F, 0.9F);
    }

    private void release(ServerLevel level, SpearMove m, @Nullable LivingEntity target) {
        int w = m.weapon;
        Vec3 from = handWorld(m, m.impact(), w);
        Vec3 aim;
        if (target != null) {
            double d = from.distanceTo(target.position());
            Vec3 lead = target.getDeltaMovement().multiply(1, 0, 1).scale(Math.min(12.0, d / 1.9) * 0.6);
            aim = target.position().add(0, target.getBbHeight() * 0.6, 0).add(lead);
        } else {
            float yaw = mob.yBodyRot * Mth.DEG_TO_RAD;
            aim = from.add(-Mth.sin(yaw) * 10, 0, Mth.cos(yaw) * 10);
        }
        Vec3 dir = aim.subtract(from);
        if (dir.lengthSqr() < 1.0E-4) dir = new Vec3(0, 0, 1);
        DwellerSpearEntity spear = new DwellerSpearEntity(ModEntities.DWELLER_SPEAR.get(), level);
        spear.launch(mob, w, from, dir);
        level.addFreshEntity(spear);
        spearId = spear.getUUID();
        missingTicks = 0;
        mob.setSpearAway(1);
        mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.SPEAR_THROW.get(), 1.8F, w == Weapon.NETHERITE ? 0.7F : 1.0F);
        com.wemmbudweller.sound.LibrarySounds.orb(mob);
        level.sendParticles(w == Weapon.NETHERITE ? SpearFx.VIOLET : SpearFx.CYAN, from.x, from.y, from.z, 14, 0.25, 0.25, 0.25, 0.0);
    }

    // ------------------------------------------------------------------------------------------ recall / safety
    /** The thrown spear reached his hand again. */
    public void onCaught(ServerLevel level) {
        if (mob.getSpearAway() == 0) return;
        mob.setSpearAway(0);
        spearId = null;
        missingTicks = 0;
        mob.setWeaponSince(level.getGameTime() - SWITCH_MID);   // only the "grow" half of the switch animation: the spear re-forms in his hand
        globalCd = Math.max(globalCd, 16);
        Vec3 hand = handWorld(null, 0, mob.getWeapon());
        boolean n = mob.getWeapon() == Weapon.NETHERITE;
        mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.SPEAR_RECALL.get(), 1.4F, n ? 0.75F : 1.2F);
        level.sendParticles(n ? SpearFx.VIOLET : SpearFx.CYAN, hand.x, hand.y, hand.z, 18, 0.3, 0.3, 0.3, 0.02);
        level.sendParticles(n ? ParticleTypes.SQUID_INK : ParticleTypes.END_ROD, hand.x, hand.y, hand.z, 10, 0.3, 0.3, 0.3, 0.05);
    }

    private void watchdog(ServerLevel level) {
        if (mob.getSpearAway() == 0 || spearId == null) {
            if (mob.getSpearAway() != 0 && spearId == null && ++missingTicks > 40) onCaught(level);
            return;
        }
        Entity e = level.getEntity(spearId);
        if (e == null || !e.isAlive()) {
            if (++missingTicks > 40) onCaught(level);   // the spear got lost (unloaded chunk, killed): it simply re-forms in his hand
        } else {
            missingTicks = 0;
        }
    }

    // ------------------------------------------------------------------------------------------ reset
    /** Back to the flail immediately (hunt ended, vanished, no target ...). Only called while nothing is visible. */
    public void reset() {
        if (!(mob.level() instanceof ServerLevel level)) return;
        rollPending = false;
        if (move != null) {
            move = null;
            tick = 0;
            mob.setAttackTick(-1);
            mob.setSpearMoveId(-1);
        }
        switchTick = -1;
        if (spearId != null) {
            Entity e = level.getEntity(spearId);
            if (e != null) e.discard();
            spearId = null;
        }
        if (mob.getWeapon() != Weapon.FLAIL) rollLock = WemmbuConfig.SPEAR_ROLL_COOLDOWN.get();
        mob.setWeapon(Weapon.FLAIL);
        mob.setSpearAway(0);
        mob.setSpearMoveId(-1);
        mob.setWeaponSince(-1000L);
        if (frenzyLeft > 0 || mob.isFrenzy()) { frenzyLeft = 0; mob.setFrenzy(false); }
        usesLeft = 0;
    }
}
