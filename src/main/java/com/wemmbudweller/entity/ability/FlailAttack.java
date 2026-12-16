package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.registry.ModSounds;
import com.wemmbudweller.sound.SoundChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * Server-side controller of every flail attack. One attack = one {@link AttackType} timeline.
 * The attack tick, type and "missed" flag are synced to clients, and the client model samples the very
 * same {@link FlailPose} curves, so the animation is driven by (not guessed from) the real logic:
 * movement, hit shapes, damage, particles and sounds all happen at the ticks listed in {@link AttackType}.
 */
public final class FlailAttack {
    private enum Shape { CONE, ARC, RING }

    private static final DustParticleOptions TRAIL = new DustParticleOptions(new Vector3f(0.55F, 0.2F, 1.0F), 1.2F);

    @Nullable private AttackType type;
    private int tick;
    private int cooldown = 20;
    private boolean missed, hitAny, forced, completed;
    private double peakY;

    public boolean isActive() { return type != null; }

    /** True once after an attack ran to its natural end (not when it was cancelled). Used for the spear roll. */
    public boolean consumeCompleted() {
        boolean c = completed;
        completed = false;
        return c;
    }

    @Nullable public AttackType current() { return type; }

    public boolean ready() { return type == null && cooldown <= 0; }

    /** Starts an attack. {@code force} ignores the cooldown (ambush, command). */
    public boolean start(WemmbuDwellerEntity mob, AttackType t, boolean force) {
        if (type != null || (!force && cooldown > 0)) return false;
        type = t;
        tick = 0;
        missed = false;
        hitAny = false;
        forced = force;
        peakY = mob.getY();
        mob.setAttackType(t.id);
        mob.setAttackMissed(false);
        mob.setAttackTick(0);
        return true;
    }

    public void cancel(WemmbuDwellerEntity mob) {
        type = null;
        completed = false;
        tick = 0;
        mob.setAttackTick(-1);
        mob.setAttackMissed(false);
    }

    public void tick(ServerLevel level, WemmbuDwellerEntity mob, @Nullable LivingEntity target) {
        if (type == null) {
            if (cooldown > 0) cooldown--;
            return;
        }
        tick++;
        mob.setAttackTick(tick);
        mob.getNavigation().stop();

        if (target != null) track(mob, target);
        move(mob);

        if (tick == 1) {
            // forced starts (ambush / command) already played the hunt roar, so don't replace it
            if (!forced) mob.audio().oneShot(SoundChannel.VOICE, ModSounds.ATTACK_WARNING.get(), 1.6F, 0.9F + level.random.nextFloat() * 0.2F);
            play(level, mob, ModSounds.FLAIL_RATTLE.get(), 1.3F, 0.8F + level.random.nextFloat() * 0.2F);
        }
        for (int s : type.swingTicks) {
            if (tick == s) play(level, mob, type.heavy ? ModSounds.FLAIL_SWING_HEAVY.get() : ModSounds.FLAIL_SWING.get(), 1.5F, 0.9F + level.random.nextFloat() * 0.15F);
        }
        for (int imp : type.impacts) {
            // sound library layer: whoosh + hit, started so that the hit inside the sample lands on the impact tick (the very short wind-ups get only the crack at the impact)
            if (imp >= 10 && tick == imp - 9) com.wemmbudweller.sound.LibrarySounds.swing(mob, type.heavy);
        }
        trail(level, mob);

        for (int i = 0; i < type.impacts.length; i++) {
            if (tick == type.impacts[i]) strike(level, mob, i);
        }

        if (missed && tick == type.missStart()) {
            // overbalanced: the flail drags along the ground and he staggers
            play(level, mob, ModSounds.FLAIL_RATTLE.get(), 1.4F, 0.6F);
            play(level, mob, ModSounds.HEAVY_STEP.get(), 1.0F, 0.7F);
        }
        if (missed && tick == type.missStart() + 9) play(level, mob, ModSounds.HEAVY_STEP.get(), 0.9F, 0.85F);

        if (tick >= type.totalFor(missed)) {
            type = null;
            tick = 0;
            completed = true;
            cooldown = WemmbuConfig.FLAIL_COOLDOWN.get();
            mob.setAttackTick(-1);
            mob.setAttackMissed(false);
        }
    }

    // ----------------------------------------------------------------- aiming / movement
    private boolean tracking() {
        return switch (type) {
            case FORWARD -> tick < 9;
            case OVERHEAD -> tick < 20;
            case RUNNING -> tick < 15;
            case HORIZONTAL -> tick < 13;
            case COMBO -> tick < 6 || (tick >= 10 && tick < 15) || (tick >= 27 && tick < 33);
            case AMBUSH -> tick < 22;
            case LEAP -> tick < 18;
            case OVERHEAD_WHIRL -> tick < 19;
            case REAPER_SWEEP -> tick < 13 || (tick >= 22 && tick < 27);
            case HAMMER_DROP -> tick < 30;
            case CROOKED_SWING -> tick < 16;
            case LUNGE_STAB -> tick < 7;
            case TWO_HAND_SMASH -> tick < 26;
            case DELAYED_WINDUP -> tick < 40;
            case SNAP_STRIKE -> tick < 4;
        };
    }

    private void track(WemmbuDwellerEntity mob, LivingEntity target) {
        if (!tracking() || missed) return;
        double dx = target.getX() - mob.getX(), dz = target.getZ() - mob.getZ();
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float rate = (type == AttackType.RUNNING || type == AttackType.AMBUSH) ? 12.0F : 30.0F;
        float yaw = Mth.approachDegrees(mob.getYRot(), want, rate);
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
    }

    private double speedAt() {
        int t = tick;
        if (missed && t >= type.missStart()) return Math.max(0.0, 0.14 * (1.0 - (t - type.missStart()) / 9.0));
        return switch (type) {
            case FORWARD -> t >= 5 && t <= 13 ? 0.30 : (t > 13 && t <= 20 ? 0.10 : 0.0);
            case OVERHEAD -> t >= 14 && t <= 24 ? 0.10 : 0.0;
            case RUNNING -> t >= 1 && t <= 17 ? 0.50 : (t > 17 && t <= 30 ? 0.38 * (1.0 - (t - 17) / 13.0) : 0.0);
            case HORIZONTAL -> t >= 8 && t <= 17 ? 0.15 : 0.0;
            case COMBO -> (t >= 3 && t <= 9) ? 0.22 : ((t >= 12 && t <= 19) ? 0.16 : ((t >= 28 && t <= 37) ? 0.20 : 0.0));
            case AMBUSH -> t >= 1 && t <= 24 ? 0.58 : (t > 24 && t <= 34 ? 0.4 * (1.0 - (t - 24) / 10.0) : 0.0);
            case LEAP -> t >= 6 && t <= 25 ? 0.5 : 0.0;
            case OVERHEAD_WHIRL -> t >= 14 && t <= 22 ? 0.10 : 0.0;
            case REAPER_SWEEP -> (t >= 8 && t <= 16) || (t >= 24 && t <= 31) ? 0.12 : 0.0;
            case HAMMER_DROP -> t >= 26 && t <= 34 ? 0.12 : 0.0;
            case CROOKED_SWING -> t >= 8 && t <= 19 ? 0.14 : 0.0;
            case LUNGE_STAB -> t >= 4 && t <= 11 ? 0.65 : (t > 11 && t <= 18 ? 0.35 * (1.0 - (t - 11) / 7.0) : 0.0);
            case TWO_HAND_SMASH -> t >= 22 && t <= 30 ? 0.10 : 0.0;
            case DELAYED_WINDUP -> t >= 44 && t <= 47 ? 0.20 : 0.0;
            case SNAP_STRIKE -> t >= 2 && t <= 6 ? 0.20 : 0.0;
        };
    }

    private void move(WemmbuDwellerEntity mob) {
        double v = speedAt();
        float yaw = mob.getYRot() * Mth.DEG_TO_RAD;
        Vec3 cur = mob.getDeltaMovement();
        double vy = cur.y;
        if (type == AttackType.LEAP) {
            peakY = Math.max(peakY, mob.getY());
            if (tick == 6) { vy = 0.95; mob.setOnGround(false); }                 // launch
            else if (tick >= 21 && tick <= 26 && !mob.onGround()) vy = -0.9;      // dive onto the target
        }
        mob.setDeltaMovement(-Mth.sin(yaw) * v, vy, Mth.cos(yaw) * v);
    }

    // ------------------------------------------------------------------------- effects
    private void play(ServerLevel level, WemmbuDwellerEntity mob, SoundEvent ev, float vol, float pitch) {
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), ev, SoundSource.HOSTILE, vol, pitch);
    }

    private boolean nearImpact() {
        for (int i : type.impacts) if (tick >= i - 8 && tick <= i + 2) return true;
        return false;
    }

    private void trail(ServerLevel level, WemmbuDwellerEntity mob) {
        if (!nearImpact() || tick < 3) return;
        Vec3 p = FlailPose.ballPosition(mob, type, tick, missed, mob.getPostureDepth());
        level.sendParticles(TRAIL, p.x, p.y, p.z, 3, 0.12, 0.12, 0.12, 0.0);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.01);
        if (tick % 2 == 0) level.sendParticles(ParticleTypes.SQUID_INK, p.x, p.y, p.z, 1, 0.1, 0.1, 0.1, 0.0);
    }

    private Shape shape(int idx) {
        return switch (type) {
            case FORWARD, RUNNING -> Shape.CONE;
            case HORIZONTAL -> Shape.ARC;
            case OVERHEAD, AMBUSH, LEAP -> Shape.RING;
            case COMBO -> idx == 0 ? Shape.CONE : (idx == 1 ? Shape.ARC : Shape.RING);
            case REAPER_SWEEP, CROOKED_SWING -> Shape.ARC;
            case HAMMER_DROP, TWO_HAND_SMASH -> Shape.RING;
            case OVERHEAD_WHIRL, LUNGE_STAB, DELAYED_WINDUP, SNAP_STRIKE -> Shape.CONE;
        };
    }

    private float damageMultiplier(int idx, WemmbuDwellerEntity mob) {
        return switch (type) {
            case FORWARD, HORIZONTAL -> 1.0F;
            case OVERHEAD -> 1.45F;
            case RUNNING -> 1.15F;
            case AMBUSH -> 1.35F;
            case COMBO -> idx == 2 ? 1.3F : 0.7F;
            case LEAP -> 1.2F + (float) Math.min(1.5, Math.max(0.0, peakY - mob.getY()) * 0.15);   // mace rule: more fall, more damage
            case OVERHEAD_WHIRL -> 1.15F;
            case REAPER_SWEEP -> 0.85F;
            case HAMMER_DROP -> 1.7F;
            case CROOKED_SWING -> 1.0F;
            case LUNGE_STAB -> 1.1F;
            case TWO_HAND_SMASH -> 1.6F;
            case DELAYED_WINDUP -> 1.35F;
            case SNAP_STRIKE -> 0.8F;
        };
    }

    private void strike(ServerLevel level, WemmbuDwellerEntity mob, int idx) {
        Shape shape = shape(idx);
        float yaw = mob.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        double reach = WemmbuConfig.FLAIL_REACH.get() + 1.0;
        Vec3 center = mob.position().add(fwd.scale(3.0));
        boolean heavy = shape == Shape.RING;

        // impact feedback
        play(level, mob, heavy ? ModSounds.FLAIL_SLAM.get() : ModSounds.FLAIL_IMPACT.get(), heavy ? 2.0F : 1.6F, 0.85F + level.random.nextFloat() * 0.2F);
        if (heavy) play(level, mob, ModSounds.HEAVY_STEP.get(), 1.2F, 0.6F);
        if (heavy) com.wemmbudweller.sound.LibrarySounds.impact(mob, type == AttackType.LEAP ? 1.4F : 1.1F);
        else com.wemmbudweller.sound.LibrarySounds.crack(mob);
        if (type == AttackType.LEAP) com.wemmbudweller.sound.LibrarySounds.shockwave(mob);
        BlockPos below = BlockPos.containing(center).below();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(below)), center.x, center.y + 0.1, center.z,
                heavy ? 60 : 25, heavy ? 1.4 : 0.8, 0.1, heavy ? 1.4 : 0.8, 0.25);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y + 0.3, center.z, 20, 0.8, 0.2, 0.8, 0.06);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y + 0.5, center.z, 20, 0.8, 0.4, 0.8, 0.3);

        AABB box = new AABB(mob.position(), mob.position()).inflate(reach + 1.0, 2.6, reach + 1.0);
        int hits = 0;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != mob && e.isAlive() && !(e instanceof WemmbuDwellerEntity))) {
            Vec3 to = victim.position().subtract(mob.position());
            double flat = Math.sqrt(to.x * to.x + to.z * to.z);
            double dot = flat < 1.0E-4 ? 1.0 : (to.x * fwd.x + to.z * fwd.z) / flat;
            boolean in = switch (shape) {
                case CONE -> flat <= reach && (flat < 1.0 || dot >= 0.35);
                case ARC -> flat <= reach + 0.4 && (flat < 1.0 || dot >= -0.15);
                case RING -> victim.position().distanceTo(center) <= 3.6 || flat <= 2.2;
            };
            if (!in || Math.abs(to.y) > 2.6) continue;
            hits++;
            float dmg = WemmbuConfig.FLAIL_DAMAGE.get().floatValue() * damageMultiplier(idx, mob);
            boolean blocked = victim.isBlocking();
            victim.hurt(level.damageSources().mobAttack(mob), dmg);
            ShieldStun.roll(victim, blocked);
            double kb = WemmbuConfig.FLAIL_KNOCKBACK.get() * (heavy ? 1.2 : 1.0) * (type == AttackType.RUNNING ? 1.25 : 1.0);
            victim.knockback(kb, mob.getX() - victim.getX(), mob.getZ() - victim.getZ());
            victim.hurtMarked = true;
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
            if (level.random.nextFloat() < 0.05F) {   // 5% chance of darkness per hit
                victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, type == AttackType.AMBUSH ? 160 : 100, 0, false, false));
            }
        }
        if (hits > 0) hitAny = true;
        if (idx == type.impacts.length - 1 && !hitAny) {
            missed = true;
            mob.setAttackMissed(true);
        }
    }
}
