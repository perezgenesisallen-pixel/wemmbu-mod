package com.wemmbudweller.client;

import com.wemmbudweller.config.WemmbuClientConfig;
import net.minecraft.util.Mth;

/** Client-side smoothed copy of the dread level the server sends us. */
public final class ClientDreadState {
    private static float current, target;
    private static int ttl;
    private static boolean hunting;
    private static int pulseTicks, pulseMax;
    private static float pulseStrength;

    private ClientDreadState() {}

    public static void onDread(float intensity, boolean isHunting) {
        if (intensity >= target || ttl <= 0) target = intensity;
        ttl = 25;
        hunting = isHunting;
    }

    public static void onPulse(int ticks, float strength) {
        pulseTicks = ticks;
        pulseMax = Math.max(1, ticks);
        pulseStrength = strength;
    }

    public static void tick() {
        if (ttl > 0 && --ttl == 0) { target = 0; hunting = false; }
        current += (target - current) * 0.08F;
        if (current < 0.003F) current = 0;
        if (pulseTicks > 0) pulseTicks--;
    }

    /** 0..1 after applying the user's intensity setting. */
    public static float intensity() {
        return Mth.clamp(current * WemmbuClientConfig.EFFECT_INTENSITY.get().floatValue(), 0.0F, 1.0F);
    }

    public static boolean isHunting() { return hunting && current > 0.05F; }

    public static boolean pulseActive() { return pulseTicks > 0; }

    /** 0..1 strength of the current glitch pulse, fading out. */
    public static float pulse() {
        if (pulseTicks <= 0) return 0;
        return pulseStrength * ((float) pulseTicks / pulseMax) * WemmbuClientConfig.EFFECT_INTENSITY.get().floatValue();
    }
}
