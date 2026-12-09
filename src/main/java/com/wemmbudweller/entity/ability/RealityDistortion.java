package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.DwellerState;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.network.DreadPacket;
import com.wemmbudweller.network.GlitchPulsePacket;
import com.wemmbudweller.network.ModNetwork;
import com.wemmbudweller.registry.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.joml.Vector3f;

/**
 * Server half of "reality distortion": per-player dread values, darkness aura, aura particles
 * and hallucinated sounds that only the targeted player hears. The client half lives in ClientEvents.
 */
public final class RealityDistortion {
    private static final DustParticleOptions SHADOW_DUST = new DustParticleOptions(new Vector3f(0.05F, 0.0F, 0.1F), 1.8F);

    private final java.util.Set<java.util.UUID> nearPlayers = new java.util.HashSet<>();

    public void tick(ServerLevel level, WemmbuDwellerEntity mob, ServerPlayer target, DwellerState state) {
        int t = mob.tickCount;
        boolean hunting = state == DwellerState.HUNTING;
        boolean vanished = state == DwellerState.VANISHED;
        double radius = WemmbuConfig.DISTORTION_RADIUS.get();

        if (t % 10 == 0) {
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator()) continue;
                double d = mob.distanceTo(p);
                if (d > radius) continue;
                float base = (float) (1.0 - d / radius);
                float v = base * base * 1.2F;
                if (hunting) v += 0.3F + Math.min(0.3F, mob.getDwellerBrain().huntTicks() / 4000.0F);   // the fog thickens the longer the hunt lasts
                if (vanished) v *= 0.4F;
                ModNetwork.sendTo(p, new DreadPacket(Math.min(1.0F, v), hunting));
                // darkness is a 10% roll each time a player walks into range, not a constant effect
                if (d < 26 && !vanished) {
                    if (nearPlayers.add(p.getUUID()) && WemmbuConfig.DARKNESS_AURA.get() && level.random.nextFloat() < 0.10F) {
                        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 0, false, false, false));
                    }
                } else if (d >= 30) {
                    nearPlayers.remove(p.getUUID());
                }
            }
        }

        if (WemmbuConfig.AURA_PARTICLES.get() && !vanished && t % 3 == 0) {
            level.sendParticles(ParticleTypes.SQUID_INK, mob.getX(), mob.getY() + 1.2, mob.getZ(), 1, 0.35, 1.2, 0.35, 0.01);
            level.sendParticles(SHADOW_DUST, mob.getX(), mob.getY() + 0.6, mob.getZ(), 1, 0.4, 0.6, 0.4, 0.0);
            if (hunting && t % 6 == 0) {
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + 1.4, mob.getZ(), 2, 0.3, 1.2, 0.3, 0.04);
            }
        }

        if (target != null && !vanished && WemmbuConfig.HALLUCINATION_SOUNDS.get() && t % 20 == 0) {
            float chance = hunting ? 0.12F : 0.06F;
            if (level.random.nextFloat() < chance) hallucinate(level, target);
        }
    }

    /** Plays a believable-but-wrong sound near the player, heard only by them. */
    public void hallucinate(ServerLevel level, ServerPlayer p) {
        RandomSource r = level.random;
        SoundEvent[] pool = {
                ModSounds.STEP.get(), ModSounds.ECHO.get(), ModSounds.AMBIENT.get(), ModSounds.FLAIL_RATTLE.get(),
                SoundEvents.WOODEN_DOOR_OPEN, SoundEvents.WOODEN_DOOR_CLOSE, SoundEvents.GRAVEL_STEP, SoundEvents.CHAIN_STEP
        };
        SoundEvent s = pool[r.nextInt(pool.length)];
        double ang = r.nextDouble() * Math.PI * 2, d = 5 + r.nextDouble() * 8;
        double x = p.getX() + Math.cos(ang) * d, z = p.getZ() + Math.sin(ang) * d;
        float vol = 0.5F + r.nextFloat() * 0.5F, pitch = 0.6F + r.nextFloat() * 0.4F;
        p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(s), SoundSource.HOSTILE,
                x, p.getY(), z, vol, pitch, r.nextLong()));
        if (r.nextInt(4) == 0) ModNetwork.sendTo(p, new GlitchPulsePacket(4, 0.25F));
    }
}
