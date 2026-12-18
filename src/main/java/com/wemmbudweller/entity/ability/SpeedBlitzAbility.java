package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.network.GlitchPulsePacket;
import com.wemmbudweller.network.ModNetwork;
import com.wemmbudweller.sound.LibrarySounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * SPEED BLITZ: a short charge-up, then he streaks in a straight line THROUGH the player (and a few blocks past), hurting every player in
 * the path once and smashing the blocks in the way (up to a hardness limit, needs mobGriefing). A player who holds up a shield facing him
 * stops the blitz: no damage, he is thrown back, staggers, and the SPEED BLITZ FAIL sound plays.
 * Server-side only; the movement is plain position updates (no physics while streaking), so every client just sees him move.
 */
public final class SpeedBlitzAbility {
    public static final int NONE = 0, WINDUP = 1, DASH = 2, STAGGER = 3;
    private static final int WINDUP_TICKS = 14, STAGGER_TICKS = 22;
    private static final double STEP = 0.5D;            // collision / hit sub-step (blocks)
    private static final double SPEED = 2.0D;           // blocks per tick while streaking
    private static final double OVERSHOOT = 5.0D;       // how far past the player he runs
    private static final int MAX_BLOCKS_PER_BLITZ = 150;
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(0.25F, 0.0F, 0.45F), 1.5F);

    private final WemmbuDwellerEntity mob;
    private int phase = NONE, tick, cooldown = 200, checkTimer = 40;
    private UUID targetId;
    private Vec3 dir = Vec3.ZERO;
    private double total, travelled;
    private int broken;
    private final Set<UUID> hit = new HashSet<>();
    private boolean savedNoGravity;

    public SpeedBlitzAbility(WemmbuDwellerEntity mob) { this.mob = mob; }

    public boolean active() { return phase != NONE; }

    public String describe() { return "blitz=" + phase + "/" + tick + " cd=" + cooldown; }

    /** Hunting hook. Own chance and cooldown, see the speedBlitz config. */
    public boolean tryStart(ServerLevel level, ServerPlayer p) {
        if (cooldown > 0) cooldown--;
        if (!WemmbuConfig.BLITZ_ENABLED.get() || phase != NONE || cooldown > 0) return false;
        if (mob.getWeapon() != Weapon.FLAIL || mob.getSpearAway() != 0 || mob.isCloaked() || mob.isVanished() || !mob.posture().isStanding()) return false;
        if (--checkTimer > 0) return false;
        checkTimer = 20;
        if (!valid(p) || !mob.hasLineOfSight(p)) return false;
        double d = mob.distanceTo(p);
        if (d < WemmbuConfig.BLITZ_MIN_RANGE.get() || d > WemmbuConfig.BLITZ_MAX_RANGE.get()) return false;
        if (level.random.nextInt(100) >= WemmbuConfig.BLITZ_CHANCE.get()) return false;
        begin(level, p);
        return true;
    }

    /** Command: start now, ignoring dice and cooldown. */
    public String force(ServerLevel level, ServerPlayer p) {
        if (active()) return "The speed blitz is already running.";
        if (mob.getWeapon() != Weapon.FLAIL || mob.getSpearAway() != 0) return "He is holding something else right now.";
        begin(level, p);
        return "He charges up a speed blitz.";
    }

    private static boolean valid(Player p) { return p.isAlive() && !p.isSpectator() && !p.isCreative() && !p.isRemoved(); }

    private void begin(ServerLevel level, ServerPlayer p) {
        phase = WINDUP;
        tick = 0;
        targetId = p.getUUID();
        hit.clear();
        broken = 0;
        mob.getNavigation().stop();
        mob.setGlitchTicks(WINDUP_TICKS);
        LibrarySounds.speedBlitz(mob);
    }

    public void reset() {
        if (phase == DASH) release();
        phase = NONE;
        tick = 0;
        targetId = null;
    }

    private void grab() {
        savedNoGravity = mob.isNoGravity();
        mob.noPhysics = true;
        mob.setNoGravity(true);
    }

    private void release() {
        mob.noPhysics = false;
        mob.setNoGravity(savedNoGravity);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.fallDistance = 0;
    }

    public void tick(ServerLevel level) {
        if (phase == NONE) return;
        tick++;
        ServerPlayer p = targetId == null ? null : level.getServer().getPlayerList().getPlayer(targetId);
        switch (phase) {
            case WINDUP -> {
                mob.getNavigation().stop();
                mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
                if (p == null || !valid(p) || p.level() != level) { finish(); return; }
                mob.faceTowards(p);
                mob.getLookControl().setLookAt(p, 90.0F, 90.0F);
                // the charge: dark motes pulled into his chest, rising shake
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + 1.4, mob.getZ(), 4 + tick / 3, 0.5, 0.9, 0.5, 0.15);
                if (tick % 3 == 0) level.sendParticles(DUST, mob.getX(), mob.getY() + 1.2, mob.getZ(), 6, 0.4, 0.8, 0.4, 0.0);
                if (tick >= WINDUP_TICKS) launch(level, p);
            }
            case DASH -> tickDash(level);
            case STAGGER -> {
                mob.getNavigation().stop();
                if (tick % 4 == 0) level.sendParticles(ParticleTypes.CRIT, mob.getX(), mob.getY() + 1.5, mob.getZ(), 3, 0.3, 0.5, 0.3, 0.05);
                if (tick >= STAGGER_TICKS) finish();
            }
            default -> { }
        }
    }

    private void launch(ServerLevel level, ServerPlayer p) {
        Vec3 from = mob.position();
        Vec3 to = p.position().add(0, 0.1, 0);
        double dy = Math.max(-3.0, Math.min(3.0, to.y - from.y));
        Vec3 v = new Vec3(to.x - from.x, dy, to.z - from.z);
        double len = v.length();
        if (len < 1.0E-3) { finish(); return; }
        dir = v.scale(1.0 / len);
        total = len + OVERSHOOT;
        travelled = 0;
        phase = DASH;
        tick = 0;
        grab();
        float yaw = (float) (Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        mob.setYRot(yaw);
        mob.yBodyRot = yaw;
        mob.yHeadRot = yaw;
        level.sendParticles(ParticleTypes.POOF, from.x, from.y + 0.2, from.z, 14, 0.4, 0.1, 0.4, 0.1);
    }

    private void tickDash(ServerLevel level) {
        double budget = SPEED;
        while (budget > 1.0E-4 && travelled < total) {
            double step = Math.min(STEP, Math.min(budget, total - travelled));
            Vec3 next = mob.position().add(dir.scale(step));
            AABB box = mob.getDimensions(mob.getPose()).makeBoundingBox(next).inflate(0.1);
            if (!clearOrSmash(level, box)) { endDash(level, false); return; }     // something he cannot break: he stops in front of it
            mob.setPos(next.x, next.y, next.z);
            travelled += step;
            budget -= step;
            trail(level, next);
            for (ServerPlayer p : level.players()) {
                if (!valid(p) || hit.contains(p.getUUID())) continue;
                if (!p.getBoundingBox().inflate(0.5, 0.3, 0.5).intersects(mob.getBoundingBox())) continue;
                hit.add(p.getUUID());
                if (strike(level, p)) return;      // blocked by a shield: the blitz is over
            }
        }
        mob.setDeltaMovement(dir.scale(0.4));
        mob.fallDistance = 0;
        if (travelled >= total - 1.0E-4) endDash(level, true);
    }

    /** True when every solid block in the box is gone or was smashed; false when something unbreakable (or griefing is off) is in the way. */
    private boolean clearOrSmash(ServerLevel level, AABB box) {
        boolean grief = WemmbuConfig.BLITZ_BREAK_BLOCKS.get() && ForgeEventFactory.getMobGriefingEvent(level, mob);
        double maxH = WemmbuConfig.BLITZ_MAX_HARDNESS.get();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = (int) Math.floor(box.minX); x <= (int) Math.floor(box.maxX); x++)
            for (int y = (int) Math.floor(box.minY); y <= (int) Math.floor(box.maxY); y++)
                for (int z = (int) Math.floor(box.minZ); z <= (int) Math.floor(box.maxZ); z++) {
                    pos.set(x, y, z);
                    BlockState st = level.getBlockState(pos);
                    if (st.isAir() || !st.getFluidState().isEmpty() && st.getCollisionShape(level, pos).isEmpty()) continue;
                    if (st.getCollisionShape(level, pos).isEmpty()) {
                        // plants, torches, snow layers and the like: swept away
                        if (grief && st.getDestroySpeed(level, pos) >= 0) level.destroyBlock(pos.immutable(), true, mob);
                        continue;
                    }
                    float h = st.getDestroySpeed(level, pos);
                    if (!grief || h < 0 || h > maxH || broken >= MAX_BLOCKS_PER_BLITZ) return false;
                    level.destroyBlock(pos.immutable(), true, mob);
                    broken++;
                }
        return true;
    }

    /** @return true when a shield stopped the blitz. */
    private boolean strike(ServerLevel level, ServerPlayer p) {
        Vec3 toMob = mob.position().subtract(p.position());
        Vec3 look = p.getViewVector(1.0F);
        boolean facing = look.x * toMob.x + look.z * toMob.z > 0.0D;       // same front arc as vanilla shields
        if (p.isBlocking() && facing) {
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0F, 0.8F);
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, mob.getX(), mob.getY() + 1.4, mob.getZ(), 18, 0.4, 0.6, 0.4, 0.3);
            LibrarySounds.speedBlitzBlocked(mob);
            Vec3 back = dir.scale(-1);
            release();
            mob.setDeltaMovement(back.x * 0.7, 0.3, back.z * 0.7);
            mob.hurtMarked = true;
            mob.setGlitchTicks(STAGGER_TICKS);
            phase = STAGGER;
            tick = 0;
            cooldown = WemmbuConfig.BLITZ_COOLDOWN.get() / 2;      // a failed blitz is retried sooner
            return true;
        }
        float dmg = WemmbuConfig.BLITZ_DAMAGE.get().floatValue();
        if (p.hurt(level.damageSources().mobAttack(mob), dmg)) {
            p.knockback(0.9, -dir.x, -dir.z);
            p.hurtMarked = true;
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
            ModNetwork.sendTo(p, new GlitchPulsePacket(14, 0.55F));
        }
        level.sendParticles(ParticleTypes.CRIT, p.getX(), p.getY() + 1.0, p.getZ(), 16, 0.3, 0.5, 0.3, 0.4);
        level.sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1.0, p.getZ(), 8, 0.3, 0.5, 0.3, 0.05);
        return false;
    }

    private void trail(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1.2, at.z, 6, 0.25, 0.8, 0.25, 0.05);
        level.sendParticles(DUST, at.x, at.y + 1.2, at.z, 3, 0.25, 0.8, 0.25, 0.0);
    }

    private void endDash(ServerLevel level, boolean complete) {
        release();
        level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 0.2, mob.getZ(), 12, 0.4, 0.1, 0.4, 0.1);
        mob.setGlitchTicks(6);
        cooldown = WemmbuConfig.BLITZ_COOLDOWN.get();
        finish();
    }

    private void finish() {
        if (phase == DASH) release();
        boolean wasActive = phase != NONE;
        phase = NONE;
        tick = 0;
        targetId = null;
        if (cooldown < 60) cooldown = Math.max(cooldown, 60);
        if (wasActive) mob.getDwellerBrain().spear.onActionCompleted();
    }
}
