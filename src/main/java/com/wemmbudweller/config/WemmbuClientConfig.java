package com.wemmbudweller.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client-only visual/accessibility configuration (config/wemmbu_dweller-client.toml). */
public final class WemmbuClientConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue SCREEN_EFFECTS;
    public static final ForgeConfigSpec.DoubleValue EFFECT_INTENSITY;
    public static final ForgeConfigSpec.BooleanValue CAMERA_EFFECTS;
    public static final ForgeConfigSpec.BooleanValue FOG_EFFECTS;
    public static final ForgeConfigSpec.BooleanValue SOUND_DISTORTION;
    public static final ForgeConfigSpec.BooleanValue REDUCE_FLASHING;
    public static final ForgeConfigSpec.DoubleValue SOUND_VOLUME;
    public static final ForgeConfigSpec.IntValue SOUND_FADE_IN_TICKS;
    public static final ForgeConfigSpec.IntValue SOUND_FADE_OUT_TICKS;
    public static final ForgeConfigSpec.IntValue SOUND_DESPAWN_FADE_TICKS;
    public static final ForgeConfigSpec.IntValue SOUND_TAIL_FADE_TICKS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        SCREEN_EFFECTS = b.comment("Vignette and glitch bars.").define("screenEffects", true);
        EFFECT_INTENSITY = b.comment("Global multiplier for all client effects.").defineInRange("effectIntensity", 1.0D, 0.0D, 1.5D);
        CAMERA_EFFECTS = b.comment("FOV squeeze and camera drift/roll.").define("cameraEffects", true);
        FOG_EFFECTS = b.comment("Close in the fog near the entity.").define("fogEffects", true);
        SOUND_DISTORTION = b.comment("Pitch/volume distortion of world sounds near the entity.").define("soundDistortion", true);
        REDUCE_FLASHING = b.comment("Accessibility: disables glitch bars and camera jitter pulses.").define("reduceFlashing", false);
        b.comment("Dweller sound fades (20 ticks = 1 second)").push("sound");
        SOUND_VOLUME = b.comment("Master volume of all Dweller entity sounds.").defineInRange("volume", 1.0D, 0.0D, 2.0D);
        SOUND_FADE_IN_TICKS = b.comment("Fade-in of a starting sound.").defineInRange("fadeInTicks", 15, 0, 400);
        SOUND_FADE_OUT_TICKS = b.comment("Fade-out when a sound is stopped or replaced by another on the same lane.").defineInRange("fadeOutTicks", 40, 1, 1200);
        SOUND_DESPAWN_FADE_TICKS = b.comment("Fade-out of looping sounds when he despawns, vanishes or leaves tracking range.").defineInRange("despawnFadeTicks", 80, 1, 1200);
        SOUND_TAIL_FADE_TICKS = b.comment("Fade over the last ticks of every file (also the loop crossfade length). 0 disables.").defineInRange("tailFadeTicks", 8, 0, 200);
        b.pop();
        SPEC = b.build();
    }

    private WemmbuClientConfig() {}
}
