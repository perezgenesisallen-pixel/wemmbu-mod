package com.wemmbudweller.client;

import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** Wraps a world sound and detunes/dampens it, so nearby ambience sounds "wrong". */
public class DistortedSoundInstance implements SoundInstance {
    private final SoundInstance delegate;
    private final float pitchFactor;
    private final float volumeFactor;

    public DistortedSoundInstance(SoundInstance delegate, float intensity, float roll) {
        this.delegate = delegate;
        float drop = 0.45F * intensity * (0.4F + roll);
        // occasionally drop a whole octave at high dread
        this.pitchFactor = (intensity > 0.6F && roll > 0.85F) ? 0.5F : Mth.clamp(1.0F - drop, 0.5F, 1.0F);
        this.volumeFactor = Mth.clamp(1.0F - 0.35F * intensity, 0.4F, 1.0F);
    }

    @Override public ResourceLocation getLocation() { return delegate.getLocation(); }
    @Override public WeighedSoundEvents resolve(SoundManager manager) { return delegate.resolve(manager); }
    @Override public Sound getSound() { return delegate.getSound(); }
    @Override public SoundSource getSource() { return delegate.getSource(); }
    @Override public boolean isLooping() { return delegate.isLooping(); }
    @Override public boolean isRelative() { return delegate.isRelative(); }
    @Override public int getDelay() { return delegate.getDelay(); }
    @Override public float getVolume() { return delegate.getVolume() * volumeFactor; }
    @Override public float getPitch() { return delegate.getPitch() * pitchFactor; }
    @Override public double getX() { return delegate.getX(); }
    @Override public double getY() { return delegate.getY(); }
    @Override public double getZ() { return delegate.getZ(); }
    @Override public Attenuation getAttenuation() { return delegate.getAttenuation(); }
}
