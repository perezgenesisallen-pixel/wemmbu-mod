package com.wemmbudweller.sound;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

/**
 * The layered sound library built from the sound-effect video (see tools/sound_library). Every call here ADDS a sound on top of the
 * original one that already plays at the same moment; no original sound is replaced or removed, and the two config switches
 * (soundLibrary.layers / soundLibrary.loops) turn the layers off again. All sounds are positional world sounds at the Dweller.
 */
public final class LibrarySounds {
    private LibrarySounds() {}

    public static boolean on() { return WemmbuConfig.LIBRARY_SOUNDS.get() && WemmbuConfig.LIBRARY_VOLUME.get() > 0.0D; }

    public static boolean loopsOn() { return on() && WemmbuConfig.LIBRARY_LOOPS.get(); }

    public static float volume() { return WemmbuConfig.LIBRARY_VOLUME.get().floatValue(); }

    private static float jitter(RandomSource r, float centre, float spread) { return centre + (r.nextFloat() - 0.5F) * 2.0F * spread; }

    private static void play(Entity at, SoundEvent ev, float vol, float pitch) {
        if (!on() || !(at.level() instanceof ServerLevel level) || at.isSilent()) return;
        level.playSound(null, at.getX(), at.getY(), at.getZ(), ev, SoundSource.HOSTILE, vol * volume(), pitch);
    }

    private static void playAt(ServerLevel level, double x, double y, double z, SoundEvent ev, float vol, float pitch) {
        if (!on()) return;
        level.playSound(null, x, y, z, ev, SoundSource.HOSTILE, vol * volume(), pitch);
    }

    // ---- locomotion
    /** A footstep: layered on the original step sound. */
    public static void step(WemmbuDwellerEntity mob, boolean heavy) {
        play(mob, ModSounds.LIB_STEP.get(), heavy ? 1.25F : 0.7F, jitter(mob.getRandom(), heavy ? 0.9F : 1.05F, 0.1F));
    }

    /** A growl: when the hunt starts and now and then while he chases. */
    public static void growl(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_GROWL.get(), 1.1F, jitter(mob.getRandom(), 1.0F, 0.08F));
    }

    // ---- attacks
    /** Whoosh + hit, started 9 ticks (0.45 s, where the hit sits inside the sample) before the impact tick. */
    public static void swing(WemmbuDwellerEntity mob, boolean heavy) {
        play(mob, ModSounds.LIB_SWING.get(), heavy ? 1.3F : 1.0F, jitter(mob.getRandom(), heavy ? 0.85F : 1.0F, 0.07F));
    }

    /** Bright crack on a light impact. */
    public static void crack(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_CRACK.get(), 1.0F, jitter(mob.getRandom(), 1.0F, 0.08F));
    }

    /** Heavy impact layer (slams, ground pound, body slam, leap). */
    public static void impact(WemmbuDwellerEntity mob, float vol) {
        play(mob, ModSounds.LIB_IMPACT.get(), vol, jitter(mob.getRandom(), 0.95F, 0.08F));
    }

    public static void shockwave(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_SHOCKWAVE.get(), 1.3F, jitter(mob.getRandom(), 1.0F, 0.05F));
    }

    // ---- reactions
    public static void hurt(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_HURT.get(), 1.0F, jitter(mob.getRandom(), 1.0F, 0.1F));
    }

    public static void awaken(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_AWAKEN.get(), 1.2F, 1.0F);
    }

    // ---- Berserker
    public static void transform(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_TRANSFORM.get(), 1.0F, 1.0F);
    }

    public static void scream(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_SCREAM.get(), 1.0F, jitter(mob.getRandom(), 1.0F, 0.05F));
    }

    // ---- special abilities
    public static void warp(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_WARP.get(), 1.0F, jitter(mob.getRandom(), 1.0F, 0.1F));
    }

    public static void warpAt(ServerLevel level, double x, double y, double z) {
        playAt(level, x, y, z, ModSounds.LIB_WARP.get(), 1.2F, jitter(level.random, 0.9F, 0.1F));
    }

    public static void teleport(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_TELEPORT.get(), 1.0F, jitter(mob.getRandom(), 1.0F, 0.1F));
    }

    private static long lastTeleportFail = -1000L;

    /**
     * The teleport voices (cut from the teleport sound sheet: WARP, WARP 3, SPEED BLITZ, SPEED BLITZ 2, SPEED BLITZ FAIL). Picked by what kind of
     * hop it was: a long jump is the heavy WARP 3, a medium one the WARP, a short fast one one of the two SPEED BLITZ sounds.
     */
    public static void teleportHop(WemmbuDwellerEntity mob, double hopDistance) {
        RandomSource r = mob.getRandom();
        SoundEvent ev;
        if (hopDistance >= 22.0D) ev = ModSounds.LIB_TP_WARP3.get();
        else if (hopDistance >= 12.0D) ev = r.nextInt(3) == 0 ? ModSounds.LIB_TP_WARP3.get() : ModSounds.LIB_TP_WARP.get();
        else if (hopDistance >= 7.0D) ev = r.nextBoolean() ? ModSounds.LIB_TP_WARP.get() : ModSounds.LIB_TP_BLITZ.get();
        else ev = r.nextBoolean() ? ModSounds.LIB_TP_BLITZ.get() : ModSounds.LIB_TP_BLITZ2.get();
        play(mob, ev, 1.0F, jitter(r, 1.0F, 0.04F));
    }

    /** The Speed Blitz charge / streak voice: SPEED BLITZ or SPEED BLITZ 2. */
    public static void speedBlitz(WemmbuDwellerEntity mob) {
        RandomSource r = mob.getRandom();
        play(mob, r.nextBoolean() ? ModSounds.LIB_TP_BLITZ.get() : ModSounds.LIB_TP_BLITZ2.get(), 1.2F, jitter(r, 1.0F, 0.03F));
    }

    /** A Speed Blitz stopped by a shield: SPEED BLITZ FAIL (not rate limited, it always means a block). */
    public static void speedBlitzBlocked(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_TP_FAIL.get(), 1.1F, jitter(mob.getRandom(), 1.0F, 0.03F));
    }

    /** A teleport that found nowhere to land (rate limited so a retry every tick does not repeat it). */
    public static void teleportFail(WemmbuDwellerEntity mob) {
        long now = mob.level().getGameTime();
        if (now - lastTeleportFail < 60) return;
        lastTeleportFail = now;
        play(mob, ModSounds.LIB_TP_FAIL.get(), 0.9F, jitter(mob.getRandom(), 1.0F, 0.04F));
    }

    /** Orbital strike telegraph: the charge-up at the target, then the laser burst when the beam lands. */
    public static void chargeAt(ServerLevel level, double x, double y, double z) {
        playAt(level, x, y, z, ModSounds.LIB_CHARGE.get(), 1.4F, 1.0F);
    }

    public static void laserAt(ServerLevel level, double x, double y, double z) {
        playAt(level, x, y, z, ModSounds.LIB_LASER.get(), 1.5F, 1.0F);
    }

    public static void orb(WemmbuDwellerEntity mob) {
        play(mob, ModSounds.LIB_ORB.get(), 1.1F, jitter(mob.getRandom(), 1.0F, 0.08F));
    }
}
