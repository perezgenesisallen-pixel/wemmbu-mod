package com.wemmbudweller.entity.ability;

import com.wemmbudweller.registry.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Server-side visual effects of the spears: shockwave rings, trails, dark impacts. */
public final class SpearFx {
    private SpearFx() {}

    public static final DustParticleOptions CYAN = new DustParticleOptions(new Vector3f(0.30F, 0.95F, 1.0F), 1.3F);
    public static final DustParticleOptions PALE = new DustParticleOptions(new Vector3f(0.75F, 1.0F, 1.0F), 0.9F);
    public static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.45F, 0.08F, 0.75F), 1.4F);
    public static final DustParticleOptions BLACK = new DustParticleOptions(new Vector3f(0.05F, 0.03F, 0.08F), 1.8F);

    /** An expanding ring of particles, advanced once per server tick by {@link #tick}. */
    private static final class Ring {
        final ServerLevel level;
        final Vec3 c;
        final int weapon;
        final float power;
        int age;

        Ring(ServerLevel level, Vec3 c, int weapon, float power) {
            this.level = level;
            this.c = c;
            this.weapon = weapon;
            this.power = power;
        }
    }

    private static final List<Ring> RINGS = new ArrayList<>();
    private static final int RING_TICKS = 9;

    public static void play(ServerLevel level, Vec3 at, SoundEvent ev, float vol, float pitch) {
        level.playSound(null, at.x, at.y, at.z, ev, SoundSource.HOSTILE, vol, pitch);
    }

    /** Diamond: bright cyan shockwave. Netherite: black/violet shockwave with ink and soul smoke. */
    public static void shockwave(ServerLevel level, Vec3 at, int weapon, float power) {
        synchronized (RINGS) { RINGS.add(new Ring(level, at, weapon, power)); }
        if (weapon == Weapon.NETHERITE) {
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 0.5, at.z, 30, 0.4, 0.5, 0.4, 0.25);
            level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y + 0.3, at.z, 30, 0.5, 0.3, 0.5, 0.12);
        } else {
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.5, at.z, 25, 0.4, 0.5, 0.4, 0.2);
            level.sendParticles(ParticleTypes.SONIC_BOOM, at.x, at.y + 0.6, at.z, 1, 0, 0, 0, 0);
        }
    }

    /** Called every level tick (ModEvents). */
    public static void tick(ServerLevel level) {
        synchronized (RINGS) {
            if (RINGS.isEmpty()) return;
            Iterator<Ring> it = RINGS.iterator();
            while (it.hasNext()) {
                Ring r = it.next();
                if (r.level != level) continue;
                if (r.age >= RING_TICKS) { it.remove(); continue; }
                double radius = (0.5 + r.age * 0.62) * r.power;
                int n = 14 + (int) (radius * 6);
                for (int i = 0; i < n; i++) {
                    double a = (Math.PI * 2.0) * i / n + r.age * 0.3;
                    double x = r.c.x + Math.cos(a) * radius, z = r.c.z + Math.sin(a) * radius;
                    double y = r.c.y + 0.15 + (r.weapon == Weapon.NETHERITE ? 0.0 : 0.1 * Math.sin(a * 3 + r.age));
                    if (r.weapon == Weapon.NETHERITE) {
                        level.sendParticles(i % 3 == 0 ? VIOLET : BLACK, x, y, z, 1, 0.05, 0.05, 0.05, 0.0);
                        if (i % 5 == 0) level.sendParticles(ParticleTypes.SQUID_INK, x, y + 0.1, z, 1, 0.05, 0.12, 0.05, 0.02);
                        if (i % 7 == 0) level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y + 0.05, z, 1, 0.02, 0.05, 0.02, 0.01);
                    } else {
                        level.sendParticles(i % 2 == 0 ? CYAN : PALE, x, y, z, 1, 0.03, 0.03, 0.03, 0.0);
                        if (i % 6 == 0) level.sendParticles(ParticleTypes.END_ROD, x, y + 0.15, z, 1, 0.0, 0.02, 0.0, 0.0);
                    }
                }
                r.age++;
            }
        }
    }

    /** Flight trail of a thrown spear. */
    public static void trail(ServerLevel level, Vec3 p, int weapon) {
        if (weapon == Weapon.NETHERITE) {
            level.sendParticles(BLACK, p.x, p.y, p.z, 3, 0.15, 0.15, 0.15, 0.0);
            level.sendParticles(VIOLET, p.x, p.y, p.z, 2, 0.1, 0.1, 0.1, 0.0);
            level.sendParticles(ParticleTypes.SQUID_INK, p.x, p.y, p.z, 1, 0.12, 0.12, 0.12, 0.01);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.01);
        } else {
            level.sendParticles(CYAN, p.x, p.y, p.z, 3, 0.1, 0.1, 0.1, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0.01);
        }
    }

    /** A burst around an entity that has just been hit. */
    public static void hitBurst(ServerLevel level, LivingEntity victim, int weapon) {
        Vec3 p = victim.position().add(0, victim.getBbHeight() * 0.5, 0);
        if (weapon == Weapon.NETHERITE) {
            level.sendParticles(ParticleTypes.SQUID_INK, p.x, p.y, p.z, 16, 0.3, 0.4, 0.3, 0.06);
            level.sendParticles(VIOLET, p.x, p.y, p.z, 14, 0.35, 0.45, 0.35, 0.0);
        } else {
            level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 14, 0.3, 0.4, 0.3, 0.3);
            level.sendParticles(CYAN, p.x, p.y, p.z, 12, 0.35, 0.45, 0.35, 0.0);
        }
    }

    public static SoundEvent impactSound(int weapon) {
        return weapon == Weapon.NETHERITE ? ModSounds.SPEAR_IMPACT_NETHERITE.get() : ModSounds.SPEAR_IMPACT_DIAMOND.get();
    }
}
