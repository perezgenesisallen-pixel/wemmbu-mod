package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.ai.DwellerSpots;
import com.wemmbudweller.registry.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import com.wemmbudweller.sound.SoundChannel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Optional;

/** Unstable teleportation: short hops with particle and sound cues. */
public final class TeleportAbility {
    private static final DustParticleOptions VOID_DUST = new DustParticleOptions(new Vector3f(0.25F, 0.0F, 0.45F), 1.6F);
    private int cooldown;

    public void tick() {
        if (cooldown > 0) cooldown--;
    }

    public boolean ready() {
        return WemmbuConfig.TELEPORT_ENABLED.get() && cooldown <= 0;
    }

    public void setCooldown(int ticks) { cooldown = ticks; }

    /** Hop to a random spot near the player. */
    public boolean teleportNear(ServerLevel level, WemmbuDwellerEntity mob, Player player, double minD, double maxD, boolean fx) {
        if (!ready()) return false;
        Optional<Vec3> spot = DwellerSpots.findUnseenSpot(level, mob.getType().getDimensions(), player, player.position(), minD, maxD, 10);
        if (spot.isEmpty()) {
            // fall back to any visible spot: a blink in plain sight is allowed while hunting
            Optional<Vec3> any = DwellerSpots.findWatchSpot(level, mob.getType().getDimensions(), mob.position(), player, minD, maxD, 10);
            if (any.isEmpty()) { if (fx) com.wemmbudweller.sound.LibrarySounds.teleportFail(mob); return false; }
            spot = any;
        }
        blinkTo(level, mob, spot.get(), fx);
        cooldown = WemmbuConfig.TELEPORT_COOLDOWN.get();
        return true;
    }

    public void blinkTo(ServerLevel level, WemmbuDwellerEntity mob, Vec3 dest, boolean fx) {
        double hop = mob.position().distanceTo(dest);
        if (fx) puff(level, mob.position(), mob.getBbHeight());
        mob.getNavigation().stop();
        mob.moveTo(dest.x, dest.y, dest.z, mob.getYRot(), mob.getXRot());
        mob.setDeltaMovement(Vec3.ZERO);
        mob.fallDistance = 0;
        if (fx) {
            puff(level, dest, mob.getBbHeight());
            mob.audio().oneShot(SoundChannel.EFFECT, ModSounds.TELEPORT.get(), 1.0F, 0.8F + level.random.nextFloat() * 0.4F);
            com.wemmbudweller.sound.LibrarySounds.teleportHop(mob, hop);
            mob.setGlitchTicks(8 + level.random.nextInt(8));
        }
    }

    private static void puff(ServerLevel level, Vec3 at, double h) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + h * 0.5, at.z, 40, 0.3, h * 0.45, 0.3, 0.08);
        level.sendParticles(VOID_DUST, at.x, at.y + h * 0.5, at.z, 25, 0.35, h * 0.45, 0.35, 0.0);
        level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y + 0.2, at.z, 10, 0.3, 0.1, 0.3, 0.02);
    }
}
