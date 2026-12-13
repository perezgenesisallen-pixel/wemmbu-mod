package com.wemmbudweller.client.sound;

import com.wemmbudweller.config.WemmbuClientConfig;
import com.wemmbudweller.sound.SoundChannel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * A sound that follows its entity and owns its own volume envelope:
 * fade-in at the start, a smooth fade to exactly zero when stopped/replaced/despawned,
 * and a short tail fade over the last ticks of the file so nothing ends on a click.
 * Only the volume is changed; the original .ogg is untouched.
 * An "engine loop" is looped gaplessly by the sound engine itself (the file is built to loop), so it has no tail fade.
 */
public class DwellerSoundInstance extends AbstractTickableSoundInstance {
    private final int entityId;
    public final SoundChannel channel;
    private final boolean engineLoop;
    private float baseVolume;
    private final int fadeIn;
    private int age;
    private int fadeStart = -1, fadeDuration = 1;
    private float fadeFrom = 1.0F;
    private float envelope;
    private int lengthTicks = -1;
    private int tailTicks;

    public DwellerSoundInstance(SoundEvent event, SoundChannel channel, int entityId, float volume, float pitch,
                                double x, double y, double z, int fadeInTicks, int tailTicks, boolean engineLoop) {
        super(event, SoundSource.HOSTILE, SoundInstance.createUnseededRandom());
        this.channel = channel;
        this.entityId = entityId;
        this.engineLoop = engineLoop;
        this.baseVolume = volume;
        this.fadeIn = Math.max(0, fadeInTicks);
        this.tailTicks = engineLoop ? 0 : Math.max(0, tailTicks);
        this.pitch = pitch;
        this.looping = engineLoop;
        this.delay = 0;
        this.x = x; this.y = y; this.z = z;
        this.envelope = this.fadeIn > 0 ? 0.0F : 1.0F;
        this.volume = baseVolume * envelope * master();
    }

    private static float master() { return WemmbuClientConfig.SOUND_VOLUME.get().floatValue(); }

    /** Required: the engine refuses to start sounds that begin at volume 0 unless this is true. */
    @Override public boolean canStartSilent() { return true; }

    public boolean isFading() { return fadeStart >= 0; }

    public int age() { return age; }

    public void setBaseVolume(float v) { this.baseVolume = v; }

    /** Starts (or shortens) a fade to zero beginning at the current loudness, so there is never a jump. */
    public void fadeOut(int ticks) {
        int dur = Math.max(1, ticks);
        if (fadeStart >= 0) {
            int remaining = fadeDuration - (age - fadeStart);
            if (remaining <= dur) return;
        }
        fadeFrom = envelope;
        fadeStart = age;
        fadeDuration = dur;
    }

    /** Ticks until the file ends (after pitch), or -1 if unknown / not started yet / an engine loop. */
    public int remainingTicks() { return lengthTicks < 0 ? -1 : Math.max(0, lengthTicks - age); }

    private void resolveLength() {
        if (engineLoop) return;
        Sound s = getSound();
        if (lengthTicks >= 0 || s == null || s == net.minecraft.client.sounds.SoundManager.EMPTY_SOUND) return;
        double sec = SoundLengths.seconds(s.getLocation().getPath());
        if (sec < 0) return;
        float eff = Mth.clamp(this.pitch * s.getPitch().sample(net.minecraft.util.RandomSource.create()), 0.5F, 2.0F);
        lengthTicks = (int) Math.ceil(sec / eff * 20.0);
    }

    @Override
    public void tick() {
        age++;
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
        if (e != null && !e.isRemoved()) {
            this.x = e.getX(); this.y = e.getY() + 1.5; this.z = e.getZ();
        }
        resolveLength();

        float env = fadeIn > 0 ? Mth.clamp((float) age / fadeIn, 0.0F, 1.0F) : 1.0F;
        env = env * env * (3.0F - 2.0F * env);
        if (fadeStart >= 0) {
            float p = Mth.clamp((float) (age - fadeStart) / fadeDuration, 0.0F, 1.0F);
            env = Math.min(env, fadeFrom * (0.5F + 0.5F * Mth.cos(p * Mth.PI)));
            if (p >= 1.0F) { this.volume = 0.0F; stop(); return; }
        }
        envelope = env;
        float tail = 1.0F;
        if (lengthTicks > 0 && tailTicks > 0) {
            float left = lengthTicks - age;
            if (left <= tailTicks) tail = Mth.clamp(left / tailTicks, 0.0F, 1.0F);
            if (age > lengthTicks + 4) { stop(); return; }
        }
        this.volume = baseVolume * master() * env * tail;
    }
}
