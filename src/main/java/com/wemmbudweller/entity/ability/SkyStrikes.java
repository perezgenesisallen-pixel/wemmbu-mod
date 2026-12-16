package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.network.GlitchPulsePacket;
import com.wemmbudweller.network.ModNetwork;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Delayed sky attacks: the orbital strike (a telegraphed light beam) and the TNT bomber flyover
 * (engine sounds passing overhead, then a line of delayed blasts). Both are fully telegraphed.
 * Blocks are only destroyed when the matching config option is on (and mob griefing is allowed).
 */
public final class SkyStrikes {
    private static final class Strike {
        final double x, y, z;
        int ticks;
        final float power;
        final boolean orbital;

        Strike(double x, double y, double z, int ticks, float power, boolean orbital) {
            this.x = x; this.y = y; this.z = z; this.ticks = ticks; this.power = power; this.orbital = orbital;
        }
    }

    private static final class Flyover {
        final UUID viewer;
        final Vec3 from, to;
        int age;
        final int duration;

        Flyover(UUID viewer, Vec3 from, Vec3 to, int duration) {
            this.viewer = viewer; this.from = from; this.to = to; this.duration = duration;
        }
    }

    private final List<Strike> strikes = new ArrayList<>();
    private final List<Flyover> flyovers = new ArrayList<>();

    public boolean busy() { return !strikes.isEmpty() || !flyovers.isEmpty(); }

    public void startOrbital(ServerLevel level, WemmbuDwellerEntity mob, ServerPlayer target) {
        strikes.add(new Strike(target.getX(), target.getY(), target.getZ(), 70, 3.2F, true));
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 3.0F, 0.6F);
        com.wemmbudweller.sound.LibrarySounds.chargeAt(level, target.getX(), target.getY(), target.getZ());   // library layer: the charge-up
        ModNetwork.sendTo(target, new GlitchPulsePacket(12, 0.6F));
    }

    public void startBomber(ServerLevel level, WemmbuDwellerEntity mob, ServerPlayer target) {
        double ang = level.random.nextDouble() * Math.PI * 2;
        Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        Vec3 c = target.position();
        flyovers.add(new Flyover(target.getUUID(), c.subtract(dir.scale(60)).add(0, 38, 0), c.add(dir.scale(60)).add(0, 38, 0), 110));
        for (int i = 0; i < 9; i++) {
            double along = -16 + i * 4.0;
            double jitter = (level.random.nextDouble() - 0.5) * 5.0;
            Vec3 at = c.add(dir.scale(along)).add(side.scale(jitter));
            strikes.add(new Strike(at.x, target.getY(), at.z, 45 + i * 6, 2.0F, false));
        }
        ModNetwork.sendTo(target, new GlitchPulsePacket(10, 0.4F));
    }

    private static void sendSound(ServerPlayer p, SoundEvent ev, Vec3 at, float vol, float pitch, long seed) {
        p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(ev), SoundSource.HOSTILE,
                at.x, at.y, at.z, vol, pitch, seed));
    }

    public void tick(ServerLevel level) {
        Iterator<Flyover> fit = flyovers.iterator();
        while (fit.hasNext()) {
            Flyover f = fit.next();
            f.age++;
            if (f.age >= f.duration) { fit.remove(); continue; }
            if (f.age % 4 == 0 && level.getPlayerByUUID(f.viewer) instanceof ServerPlayer p) {
                double t = (double) f.age / f.duration;
                Vec3 pos = f.from.add(f.to.subtract(f.from).scale(t));
                sendSound(p, SoundEvents.PHANTOM_FLAP, pos, 5.0F, 0.5F, level.random.nextLong());
                if (f.age % 12 == 0) sendSound(p, SoundEvents.ELYTRA_FLYING, pos, 4.0F, 0.6F, level.random.nextLong());
            }
        }

        Iterator<Strike> it = strikes.iterator();
        while (it.hasNext()) {
            Strike s = it.next();
            s.ticks--;
            if (s.orbital) {
                level.sendParticles(ParticleTypes.END_ROD, s.x, s.y + 14, s.z, 4, 0.15, 14.0, 0.15, 0.0);
                if (s.ticks % 2 == 0) {
                    for (int k = 0; k < 12; k++) {
                        double a = k * Math.PI / 6.0 + s.ticks * 0.1;
                        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, s.x + Math.cos(a) * 3.2, s.y + 0.15, s.z + Math.sin(a) * 3.2, 1, 0, 0, 0, 0);
                    }
                }
            } else {
                double fall = Math.max(0, s.ticks) * 1.5;
                level.sendParticles(ParticleTypes.CLOUD, s.x, s.y + fall, s.z, 1, 0.05, 0.05, 0.05, 0.0);
                if (s.ticks == 20) level.playSound(null, s.x, s.y, s.z, SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 1.5F, 0.8F);
            }
            if (s.ticks <= 0) {
                boolean blocks = s.orbital ? WemmbuConfig.ORBITAL_BLOCK_DAMAGE.get() : WemmbuConfig.BOMBER_BLOCK_DAMAGE.get();
                level.explode(null, s.x, s.y, s.z, s.power, blocks ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.NONE);
                if (s.orbital) {
                    com.wemmbudweller.sound.LibrarySounds.laserAt(level, s.x, s.y, s.z);   // library layer: the beam lands
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                    if (bolt != null) {
                        bolt.moveTo(s.x, s.y, s.z);
                        bolt.setVisualOnly(true);
                        level.addFreshEntity(bolt);
                    }
                }
                it.remove();
            }
        }
    }
}
