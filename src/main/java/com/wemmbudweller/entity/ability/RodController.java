package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.DwellerHookEntity;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.network.GlitchPulsePacket;
import com.wemmbudweller.network.HookFeedbackPacket;
import com.wemmbudweller.network.ModNetwork;
import com.wemmbudweller.registry.ModEntities;
import com.wemmbudweller.registry.ModSounds;
import com.wemmbudweller.sound.SoundChannel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server side of the fishing-rod ability. Everything is decided here; the clients only draw what the entity data and the hook entity tell them.
 *
 * Timeline (phase ids are {@link RodPose}'s, synced as {@code rodPhase} + the game time it began):
 *   EQUIP (24 ticks, the flail shrinks and the rod grows: the same switch animation as the spears) -> CAST (windup, the hook leaves his hand at
 *   tick {@link RodPose#CAST_RELEASE}) -> WAIT (the hook is still flying) -> HOOKED (the line goes taut, he braces) -> REEL (strokes, the player is
 *   dragged in) -> RELEASE (arrived, line cut, time up, or the way is blocked) -> UNEQUIP (rod shrinks, flail returns).
 *   A miss goes WAIT/CAST -> MISS (he hauls the empty line back) -> UNEQUIP.
 *
 * The hooked player is moved with velocity impulses (the client moves itself, so blocks stop it exactly as they stop any walking player) and
 * a path / progress check ends the pull if the line is blocked or the player is stuck. Everything is cleaned up by {@link #reset()}.
 */
public final class RodController {
    private static final double HOOK_SPEED = 1.7;

    private final WemmbuDwellerEntity mob;
    private int phase;
    private int tick;
    private int cooldown = 160;
    private int checkTimer = 40;
    @Nullable private UUID victim;
    @Nullable private UUID hookId;
    private final Map<UUID, Long> lastHooked = new HashMap<>();

    // hook flight
    private int hookState = -1;      // -1 none, else DwellerHookEntity.FLYING / HOOKED / RETURNING
    private Vec3 hookVel = Vec3.ZERO;
    private double flown;
    private Vec3 castFrom = Vec3.ZERO;

    // pulling
    private int pulledTicks, blockedTicks, stuckTicks, progressTick;
    private double progressDist;
    private Vec3 lastPull = Vec3.ZERO;
    private int lastStroke = -1;
    private boolean forced;

    public RodController(WemmbuDwellerEntity mob) { this.mob = mob; }

    public boolean active() { return phase != RodPose.NONE; }

    public int phase() { return phase; }

    // ----------------------------------------------------------------------------------------------- geometry
    /** model-space px (as DwellerMotion returns them) to world position for an entity at {@code pos} facing {@code bodyYawDeg} */
    public static Vec3 toWorld(Vec3 pos, float bodyYawDeg, double[] model) {
        double[] f = DwellerRig.toEntityFrame(model);
        float yaw = bodyYawDeg * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 left = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        return pos.add(left.scale(f[0])).add(fwd.scale(f[2])).add(0, f[1], 0);
    }

    /** World position of the rod tip (where the line leaves the rod) for the given phase and time in it. */
    public static Vec3 tipWorld(WemmbuDwellerEntity e, Vec3 pos, float bodyYaw, float age, int phase, float t) {
        DwellerMotion.Out o = DwellerMotion.rodPose(age, e.getId(), phase, t, e.getPostureDepth());
        return toWorld(pos, bodyYaw, o.spearTip);
    }

    private Vec3 tip() {
        float t = (float) (mob.level().getGameTime() - rodSince());
        return tipWorld(mob, mob.position(), mob.yBodyRot, mob.tickCount, Math.max(phase, RodPose.CAST), Math.max(0, t));
    }

    private long rodSince() { return mob.getRodSince(); }

    // ----------------------------------------------------------------------------------------------- choosing
    /** True while a hunt tick may consider the rod. Called from the brain once per tick. @return true if the ability started. */
    public boolean tryStart(ServerLevel level, @Nullable ServerPlayer huntTarget) {
        if (!WemmbuConfig.ROD_ENABLED.get() || phase != RodPose.NONE || cooldown > 0) return false;
        if (mob.getWeapon() != Weapon.FLAIL || mob.getSpearAway() != 0 || mob.isCloaked() || mob.isVanished() || !mob.posture().isStanding()) return false;
        if (--checkTimer > 0) return false;
        checkTimer = 20;
        ServerPlayer best = null;
        double bestScore = -1.0E9;
        boolean escaping = false;
        double range = WemmbuConfig.ROD_DETECTION_RANGE.get();
        long now = level.getGameTime();
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || p.isCreative() || p.isRemoved()) continue;
            double d = mob.distanceTo(p);
            if (d > range || d < 4.5) continue;
            Long last = lastHooked.get(p.getUUID());
            if (last != null && now - last < WemmbuConfig.ROD_PLAYER_COOLDOWN.get()) continue;
            if (!clearShot(level, p)) continue;
            boolean esc = WemmbuConfig.ROD_PRIORITISE_ESCAPING.get() && isEscaping(p, d);
            double score = (esc ? 100.0 : 0.0) + (range - d) + (p == huntTarget ? 25.0 : 0.0);
            if (score > bestScore) { bestScore = score; best = p; escaping = esc; }
        }
        if (best == null) return false;
        double chance = WemmbuConfig.ROD_CHANCE.get() / 100.0;
        if (escaping) { chance = Math.min(0.95, chance * 2.6); checkTimer = 8; }
        else if (mob.distanceTo(best) < 7.0) chance *= 0.5;       // up close he prefers to swing
        if (level.random.nextDouble() >= chance) return false;
        forced = false;
        begin(level, best);
        return true;
    }

    /** Command: start now, ignoring the dice and the cooldowns. */
    public String force(ServerLevel level, ServerPlayer p) {
        if (active()) return "The rod is already in use.";
        if (mob.getWeapon() != Weapon.FLAIL || mob.getSpearAway() != 0) return "He is holding something else right now.";
        forced = true;
        begin(level, p);
        return "He conjures a fishing rod.";
    }

    private boolean clearShot(ServerLevel level, ServerPlayer p) {
        Vec3 from = mob.position().add(0, 2.4, 0);
        Vec3 to = p.position().add(0, p.getBbHeight() * 0.6, 0);
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() == HitResult.Type.MISS;
    }

    /** Running away: clearly moving, and moving away from him. */
    private boolean isEscaping(ServerPlayer p, double dist) {
        if (dist < 5.0) return false;
        double vx = p.getX() - p.xo, vz = p.getZ() - p.zo;
        double sp = Math.sqrt(vx * vx + vz * vz);
        if (sp < 0.12) return false;
        double dx = p.getX() - mob.getX(), dz = p.getZ() - mob.getZ();
        double dl = Math.sqrt(dx * dx + dz * dz);
        if (dl < 1.0E-3) return false;
        return (vx * dx + vz * dz) / (sp * dl) > 0.45;
    }

    // ----------------------------------------------------------------------------------------------- state machine
    private void setPhase(int p) {
        phase = p;
        tick = 0;
        mob.setRod(p, mob.level().getGameTime());
    }

    private void begin(ServerLevel level, ServerPlayer p) {
        victim = p.getUUID();
        pulledTicks = blockedTicks = stuckTicks = 0;
        lastStroke = -1;
        hookState = -1;
        setPhase(RodPose.EQUIP);
        mob.setWeaponSince(level.getGameTime());
        mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.WEAPON_SWITCH.get(), 1.3F, 0.7F);
        mob.faceTowards(p);
    }

    @Nullable
    private ServerPlayer victim(ServerLevel level) {
        if (victim == null) return null;
        Entity e = level.getPlayerByUUID(victim);
        if (e instanceof ServerPlayer sp && sp.isAlive() && !sp.isRemoved() && !sp.isSpectator()) return sp;
        return null;
    }

    private void holdStill(@Nullable ServerPlayer p, float rate) {
        mob.getNavigation().stop();
        Vec3 dm = mob.getDeltaMovement();
        mob.setDeltaMovement(0, dm.y, 0);
        if (p != null) {
            double dx = p.getX() - mob.getX(), dz = p.getZ() - mob.getZ();
            float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            float yaw = Mth.approachDegrees(mob.getYRot(), want, rate);
            mob.setYRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setYHeadRot(yaw);
            mob.getLookControl().setLookAt(p, 60.0F, 60.0F);
        }
    }

    /** Called every brain tick (any state). */
    public void tick(ServerLevel level) {
        if (cooldown > 0 && phase == RodPose.NONE) cooldown--;
        if (phase == RodPose.NONE) return;
        tick++;
        ServerPlayer p = victim(level);
        boolean ending = phase == RodPose.RELEASE || phase == RodPose.UNEQUIP || phase == RodPose.MISS;
        holdStill(p, ending ? 12.0F : 28.0F);
        tickHook(level, p);

        switch (phase) {
            case RodPose.EQUIP -> {
                if (tick == 1 || tick == 6) level.sendParticles(ParticleTypes.SQUID_INK, mob.getX(), mob.getY() + 2.2, mob.getZ(), 4, 0.3, 0.4, 0.3, 0.02);
                if (tick == SpearController.SWITCH_MID) {
                    mob.setWeapon(Weapon.ROD);
                    Vec3 h = tip();
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL, h.x, h.y - 1.5, h.z, 26, 0.3, 0.5, 0.3, 0.2);
                    level.sendParticles(ParticleTypes.SQUID_INK, h.x, h.y - 1.5, h.z, 14, 0.3, 0.5, 0.3, 0.03);
                }
                if (p == null) { abort(); return; }
                if (tick >= SpearController.SWITCH_TICKS) setPhase(RodPose.CAST);
            }
            case RodPose.CAST -> {
                if (p == null) { abort(); return; }
                if (tick == 1) mob.audio().oneShot(SoundChannel.VOICE, ModSounds.ATTACK_WARNING.get(), 1.3F, 0.8F);
                if (tick == RodPose.CAST_RELEASE) launch(level, p);
                if (tick >= RodPose.CAST_TICKS) {
                    if (hookState == DwellerHookEntity.HOOKED) setPhase(RodPose.HOOKED);
                    else if (hookState == DwellerHookEntity.FLYING) setPhase(RodPose.WAIT);
                    else setPhase(RodPose.MISS);
                }
            }
            case RodPose.WAIT -> {
                if (p == null) { startRelease(level, false); return; }
                if (hookState == DwellerHookEntity.HOOKED) setPhase(RodPose.HOOKED);
                else if (hookState != DwellerHookEntity.FLYING || tick > 60) { retrieve(); setPhase(RodPose.MISS); }
            }
            case RodPose.HOOKED -> {
                if (p == null) { startRelease(level, false); return; }
                pull(level, p, 0.45 + 0.35 * Mth.clamp(tick / 3.0, 0.0, 1.0), false);
                if (tick >= RodPose.HOOKED_TICKS) setPhase(RodPose.REEL);
            }
            case RodPose.REEL -> {
                if (p == null) { startRelease(level, false); return; }
                int u = tick % RodPose.REEL_CYCLE;
                int stroke = RodPose.strokeIndex(tick);
                if (u == 1 && stroke != lastStroke) {
                    lastStroke = stroke;
                    mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.ROD_REEL.get(), 1.0F, 0.9F + level.random.nextFloat() * 0.2F);
                    ModNetwork.sendTo(p, new HookFeedbackPacket(HookFeedbackPacket.TUG, 1.0F));
                }
                double f = 0.35 + 0.65 * RodPose.stroke(u);
                pull(level, p, 0.5 + 0.5 * Mth.clamp(tick / 10.0, 0.0, 1.0) * f / 1.0, true);
            }
            case RodPose.MISS -> {
                if (tick == 2) mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.ROD_REEL.get(), 0.8F, 1.25F);
                if (tick == RodPose.MISS_CYCLE + 2) mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.ROD_REEL.get(), 0.7F, 1.35F);
                if (tick >= RodPose.MISS_TICKS && hookState == -1) startUnequip(level);
                else if (tick >= RodPose.MISS_TICKS + 20) { discardHook(); startUnequip(level); }
            }
            case RodPose.RELEASE -> {
                if (tick >= RodPose.RELEASE_TICKS && hookState == -1) startUnequip(level);
                else if (tick >= RodPose.RELEASE_TICKS + 20) { discardHook(); startUnequip(level); }
            }
            case RodPose.UNEQUIP -> {
                if (tick == SpearController.SWITCH_MID) {
                    mob.setWeapon(Weapon.FLAIL);
                    Vec3 h = tip();
                    level.sendParticles(ParticleTypes.SQUID_INK, h.x, h.y - 1.5, h.z, 14, 0.3, 0.5, 0.3, 0.03);
                }
                if (tick >= SpearController.SWITCH_TICKS) finish(level);
            }
            default -> { }
        }
    }

    private void startUnequip(ServerLevel level) {
        setPhase(RodPose.UNEQUIP);
        mob.setWeaponSince(level.getGameTime());
    }

    private void finish(ServerLevel level) {
        setPhase(RodPose.NONE);
        mob.setWeapon(Weapon.FLAIL);
        cooldown = WemmbuConfig.ROD_COOLDOWN.get();
        victim = null;
        mob.getDwellerBrain().spear.onActionCompleted();     // an ability was used: the weapon roll is due
    }

    /** the victim vanished before anything happened: put everything away */
    private void abort() {
        discardHook();
        victim = null;
        if (mob.getWeapon() == Weapon.ROD) {
            startUnequip((ServerLevel) mob.level());
        } else {
            setPhase(RodPose.NONE);
            mob.setWeaponSince(-1000L);
            cooldown = 60;
        }
    }

    // ----------------------------------------------------------------------------------------------- the hook
    private void launch(ServerLevel level, ServerPlayer p) {
        Vec3 from = tip();
        castFrom = from;
        double acc = WemmbuConfig.ROD_ACCURACY.get();
        Vec3 chest = p.position().add(0, p.getBbHeight() * 0.6, 0);
        double d = from.distanceTo(chest);
        double flightTicks = d / HOOK_SPEED;
        Vec3 pv = new Vec3(p.getX() - p.xo, 0, p.getZ() - p.zo);
        Vec3 aim = chest.add(pv.scale(flightTicks * acc));
        double spread = (1.0 - acc) * 2.2 + 0.1;
        aim = aim.add((level.random.nextGaussian()) * spread * 0.5, level.random.nextGaussian() * spread * 0.35, level.random.nextGaussian() * spread * 0.5);
        Vec3 dir = aim.subtract(from);
        if (dir.lengthSqr() < 1.0E-4) dir = new Vec3(0, 0, 1);
        // compensate the small gravity so a long cast still arrives where it was aimed
        dir = dir.add(0, 0.006 * flightTicks * flightTicks * 0.5 / Math.max(1.0, flightTicks), 0).normalize();
        hookVel = dir.scale(HOOK_SPEED);
        flown = 0;
        DwellerHookEntity hook = new DwellerHookEntity(ModEntities.DWELLER_HOOK.get(), level);
        hook.start(mob, from);
        level.addFreshEntity(hook);
        hookId = hook.getUUID();
        hookState = DwellerHookEntity.FLYING;
        hook.setState(DwellerHookEntity.FLYING);
        mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.ROD_CAST.get(), 1.6F, 0.95F + level.random.nextFloat() * 0.1F);
        com.wemmbudweller.sound.LibrarySounds.orb(mob);
        level.sendParticles(ParticleTypes.CRIT, from.x, from.y, from.z, 8, 0.15, 0.15, 0.15, 0.1);
    }

    @Nullable
    private DwellerHookEntity hook(ServerLevel level) {
        if (hookId == null) return null;
        Entity e = level.getEntity(hookId);
        return e instanceof DwellerHookEntity h && h.isAlive() ? h : null;
    }

    private void tickHook(ServerLevel level, @Nullable ServerPlayer p) {
        if (hookState == -1) return;
        DwellerHookEntity hook = hook(level);
        if (hook == null) {
            if (hookState == DwellerHookEntity.FLYING) hookState = DwellerHookEntity.RETURNING;     // lost: count it as a miss
            if (hookState == DwellerHookEntity.RETURNING || hookState == DwellerHookEntity.HOOKED && p == null) { hookState = -1; hookId = null; }
            return;
        }
        switch (hookState) {
            case DwellerHookEntity.FLYING -> {
                if (p == null) { retrieve(); return; }
                Vec3 old = hook.position();
                hookVel = hookVel.add(0, -0.006, 0);
                Vec3 nu = old.add(hookVel);
                AABB box = p.getBoundingBox().inflate(0.3);
                var hitPlayer = box.clip(old, nu);
                var hitBlock = level.clip(new ClipContext(old, nu, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, hook));
                double blockD = hitBlock.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : hitBlock.getLocation().distanceToSqr(old);
                if (hitPlayer.isPresent() && hitPlayer.get().distanceToSqr(old) <= blockD) {
                    hook.setPos(hitPlayer.get());
                    onHook(level, p, hook);
                    return;
                }
                if (hitBlock.getType() != HitResult.Type.MISS) {
                    hook.setPos(hitBlock.getLocation());
                    level.sendParticles(ParticleTypes.CRIT, hitBlock.getLocation().x, hitBlock.getLocation().y, hitBlock.getLocation().z, 5, 0.1, 0.1, 0.1, 0.05);
                    retrieve();
                    return;
                }
                flown += hookVel.length();
                hook.setPos(nu);
                hook.face(hookVel);
                if (flown >= WemmbuConfig.ROD_CAST_RANGE.get()) retrieve();
            }
            case DwellerHookEntity.HOOKED -> {
                if (p == null) { retrieve(); return; }
                hook.setPos(p.position().add(0, p.getBbHeight() * 0.62, 0));
            }
            case DwellerHookEntity.RETURNING -> {
                Vec3 tip = tip();
                Vec3 to = tip.subtract(hook.position());
                double dist = to.length();
                double step = Math.min(dist, 1.3 + flown * 0.01);
                if (dist < 1.2) {
                    hook.discard();
                    hookState = -1;
                    hookId = null;
                    return;
                }
                hook.setPos(hook.position().add(to.scale(step / dist)));
                hook.face(to);
            }
            default -> { }
        }
    }

    private void retrieve() {
        hookState = DwellerHookEntity.RETURNING;
        DwellerHookEntity h = mob.level() instanceof ServerLevel sl ? hook(sl) : null;
        if (h != null) h.setState(DwellerHookEntity.RETURNING);
    }

    private void discardHook() {
        if (mob.level() instanceof ServerLevel sl) {
            DwellerHookEntity h = hook(sl);
            if (h != null) h.discard();
        }
        hookState = -1;
        hookId = null;
    }

    private void onHook(ServerLevel level, ServerPlayer p, DwellerHookEntity hook) {
        hookState = DwellerHookEntity.HOOKED;
        hook.setState(DwellerHookEntity.HOOKED);
        lastHooked.put(p.getUUID(), level.getGameTime());
        pulledTicks = 0;
        blockedTicks = stuckTicks = 0;
        lastPull = Vec3.ZERO;
        progressTick = 0;
        progressDist = mob.distanceTo(p);
        Vec3 at = p.position().add(0, p.getBbHeight() * 0.62, 0);
        double dmg = WemmbuConfig.ROD_HOOK_DAMAGE.get();
        if (dmg > 0) p.hurt(level.damageSources().mobAttack(mob), (float) dmg);
        level.playSound(null, at.x, at.y, at.z, ModSounds.ROD_HOOK.get(), SoundSource.HOSTILE, 1.6F, 0.95F + level.random.nextFloat() * 0.1F);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 16, 0.3, 0.4, 0.3, 0.35);
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, at.x, at.y, at.z, 4, 0.25, 0.3, 0.25, 0.0);
        level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 10, 0.3, 0.4, 0.3, 0.06);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 10, 0.3, 0.4, 0.3, 0.2);
        ModNetwork.sendTo(p, new GlitchPulsePacket(14, 0.55F));
        ModNetwork.sendTo(p, new HookFeedbackPacket(HookFeedbackPacket.START, 1.0F));
        mob.audio().oneShot(SoundChannel.VOICE, ModSounds.HUNT_START.get(), 0.9F, 1.25F);
    }

    // ----------------------------------------------------------------------------------------------- the pull
    /**
     * One tick of pulling the hooked player toward him. {@code f} is the strength (0..1 of the configured speed). The velocity is eased (so there
     * is never a jerk), checked against the blocks in front of the player, and the pull is ended when the line is blocked, the player is
     * stuck, or has arrived.
     */
    private void pull(ServerLevel level, ServerPlayer p, double f, boolean reeling) {
        pulledTicks++;
        Vec3 target = mob.position();
        Vec3 pc = p.position();
        double hx = target.x - pc.x, hz = target.z - pc.z;
        double hd = Math.sqrt(hx * hx + hz * hz);

        // the line must run clear of blocks (checked rod to chest)
        Vec3 a = tip(), b = pc.add(0, p.getBbHeight() * 0.6, 0);
        boolean clear = level.clip(new ClipContext(mob.position().add(0, 2.2, 0), b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() == HitResult.Type.MISS;
        blockedTicks = clear ? 0 : blockedTicks + 1;
        if (blockedTicks > 12) { snap(level, p); return; }

        if (hd < 3.0) {                                                              // he has the player in front of him: drop the rod, take a weapon, attack
            yankToWeapon(level, p);
            return;
        }
        if (pulledTicks > WemmbuConfig.ROD_MAX_PULL_TICKS.get()) {                  // the time is up
            Vec3 cur = p.getDeltaMovement();
            p.setDeltaMovement(cur.x * 0.2, cur.y, cur.z * 0.2);
            p.hurtMarked = true;
            startRelease(level, true);
            return;
        }
        double v = WemmbuConfig.ROD_PULL_SPEED.get() * Mth.clamp(f, 0.0, 1.0);
        Vec3 dir = new Vec3(hx / hd, 0, hz / hd);
        Vec3 want = dir.scale(v);
        Vec3 vel = lastPull.scale(0.6).add(want.scale(0.4));       // eased: the player visibly accelerates and slows with each stroke
        double vy = p.getDeltaMovement().y;
        // blocks in the way: step up a block, or stop (and count it)
        AABB box = p.getBoundingBox();
        if (!level.noCollision(p, box.move(vel.x * 2.0, 0.02, vel.z * 2.0))) {
            if (level.noCollision(p, box.move(vel.x * 2.0, 1.05, vel.z * 2.0)) && p.onGround()) vy = 0.42;
            else { vel = Vec3.ZERO; stuckTicks++; }
        } else stuckTicks = Math.max(0, stuckTicks - 1);
        // a player hooked above or below him is drawn up / down a little too
        double dy = target.y - pc.y;
        if (dy > 0.8 && p.onGround()) vy = Math.max(vy, 0.30);
        lastPull = vel;
        p.setDeltaMovement(vel.x, vy, vel.z);
        p.hurtMarked = true;
        // movement restrictions while he is on the line
        p.fallDistance = 0.0F;
        p.setSprinting(false);
        if (p.isFallFlying()) p.stopFallFlying();
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 2, false, false, false));
        if (stuckTicks > 16) { snap(level, p); return; }
        if (reeling && pulledTicks % 20 == 0) {
            // no real progress over a second: the line gives
            double now = hd;
            if (progressDist - now < 0.35) { snap(level, p); return; }
            progressDist = now;
        }
        if (reeling && mob.tickCount % 3 == 0) level.sendParticles(ParticleTypes.CRIT, a.x, a.y, a.z, 1, 0.05, 0.05, 0.05, 0.0);
    }

    /**
     * The pull is over and the player stands in front of him. No fishing-style release: the rod ends at once and he switches straight to a
     * weapon (a spear, or the flail) with the spear controller's normal switch, then the normal hunt attacks. The player is held (heavily
     * slowed) for the length of the switch.
     */
    private void yankToWeapon(ServerLevel level, ServerPlayer p) {
        ModNetwork.sendTo(p, new HookFeedbackPacket(HookFeedbackPacket.END, 0.0F));
        Vec3 cur = p.getDeltaMovement();
        p.setDeltaMovement(cur.x * 0.1, cur.y, cur.z * 0.1);
        p.hurtMarked = true;
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3, false, false, false));
        Vec3 at = p.position().add(0, p.getBbHeight() * 0.6, 0);
        level.playSound(null, at.x, at.y, at.z, ModSounds.ROD_SNAP.get(), SoundSource.HOSTILE, 1.2F, 0.8F);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 12, 0.3, 0.4, 0.3, 0.25);
        mob.audio().oneShot(SoundChannel.VOICE, ModSounds.ATTACK_WARNING.get(), 1.3F, 0.75F);
        discardHook();
        int w = Weapon.FLAIL;
        if (WemmbuConfig.SPEARS_ENABLED.get()) {
            w = Weapon.roll(level.random.nextDouble(), WemmbuConfig.SPEAR_CHANCE_DIAMOND.get() * 2.0, WemmbuConfig.SPEAR_CHANCE_NETHERITE.get() * 2.0);
        }
        lastPull = Vec3.ZERO;
        setPhase(RodPose.NONE);
        cooldown = WemmbuConfig.ROD_COOLDOWN.get();
        victim = null;
        if (!mob.getDwellerBrain().spear.force(level, w, p)) {                       // (could not start the switch: plain flail)
            mob.setWeapon(Weapon.FLAIL);
            mob.setWeaponSince(-1000L);
        }
    }

    private void snap(ServerLevel level, ServerPlayer p) {
        Vec3 at = p.position().add(0, p.getBbHeight() * 0.6, 0);
        level.playSound(null, at.x, at.y, at.z, ModSounds.ROD_SNAP.get(), SoundSource.HOSTILE, 1.3F, 1.0F);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 10, 0.25, 0.3, 0.25, 0.2);
        startRelease(level, false);
    }

    private void startRelease(ServerLevel level, boolean arrived) {
        ServerPlayer p = victim(level);
        if (p != null && hookState == DwellerHookEntity.HOOKED) {
            ModNetwork.sendTo(p, new HookFeedbackPacket(HookFeedbackPacket.END, 0.0F));
        }
        if (arrived && p != null) mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.ROD_SNAP.get(), 1.0F, 0.8F);
        if (hookState != -1) retrieve();
        lastPull = Vec3.ZERO;
        setPhase(RodPose.RELEASE);
        if (arrived) mob.audio().oneShot(SoundChannel.VOICE, ModSounds.ATTACK_WARNING.get(), 1.2F, 0.7F);
    }

    // ----------------------------------------------------------------------------------------------- reset
    /** Everything off, right now: hook gone, victim let go, the flail back in his hand (death, removal, hunt over, Berserker, no target...). */
    public void reset() {
        if (phase == RodPose.NONE && hookState == -1 && hookId == null && mob.getWeapon() != Weapon.ROD) return;
        if (mob.level() instanceof ServerLevel level) {
            ServerPlayer p = victim(level);
            if (p != null && (phase == RodPose.HOOKED || phase == RodPose.REEL)) ModNetwork.sendTo(p, new HookFeedbackPacket(HookFeedbackPacket.END, 0.0F));
            discardHook();
        }
        hookState = -1;
        hookId = null;
        victim = null;
        lastPull = Vec3.ZERO;
        if (phase != RodPose.NONE) cooldown = Math.max(cooldown, WemmbuConfig.ROD_COOLDOWN.get() / 2);
        phase = RodPose.NONE;
        tick = 0;
        mob.setRod(RodPose.NONE, mob.level().getGameTime());
        if (mob.getWeapon() == Weapon.ROD) {
            mob.setWeapon(Weapon.FLAIL);
            mob.setWeaponSince(-1000L);
        }
    }

    public String describe() { return "rod phase=" + phase + " tick=" + tick + " cooldown=" + cooldown + " hook=" + hookState; }
}
