package com.wemmbudweller.entity.berserk;

/**
 * Timeline of the activation scream, shared by the server (when the chase loop is handed over) and the client (mouth,
 * shake, head raise and screen distortion all follow the same curve).
 *
 * The 75 loudness values were measured from the first 1.5 s of the file that is played (the whole 6.3 s scream of the supplied video, played once)
 * (sounds/entity/dweller/berserk_scream_intro.ogg, cut from the supplied video by tools/berserk_audio/make_berserk_audio.py)
 * as the RMS of every 20 ms window, normalised so the loudest window is 1.0:
 * a fast onset in the first 60 ms, a plateau around 0.69 until about 0.62 s, a step up from 0.62 to the peak at 0.76 s,
 * and a loud sustained part of 0.82..0.96 (the scream carries on at that level for several more seconds).
 */
public final class BerserkScream {
    private BerserkScream() {}

    /** The transformation lasts exactly this many ticks: 30 ticks = 1.5 s. */
    public static final int TICKS = 30;
    public static final float SECONDS = 1.5F;
    /** The chase loop is started this many ticks into the scream, so it fades in under the last 100 ms of the intro (which fades out by itself). */
    public static final int LOOP_START_TICK = 28;
    public static final int LOOP_FADE_IN_TICKS = 3;
    /** Seconds between two table entries. */
    public static final float STEP = 0.02F;
    /** Time of the loudest window (seconds). */
    public static final float PEAK_SECONDS = 0.76F;
    /** After the scream the screen distortion needs this many ticks to fade out completely. */
    public static final int AFTERMATH_TICKS = 50;

    private static final float[] LOUD = {
            0.077f, 0.303f, 0.519f, 0.584f, 0.614f, 0.660f, 0.684f, 0.688f, 0.675f, 0.665f,
            0.689f, 0.690f, 0.657f, 0.676f, 0.719f, 0.720f, 0.690f, 0.675f, 0.698f, 0.705f,
            0.692f, 0.696f, 0.680f, 0.643f, 0.633f, 0.650f, 0.651f, 0.650f, 0.665f, 0.640f,
            0.631f, 0.709f, 0.771f, 0.777f, 0.819f, 0.894f, 0.943f, 0.987f, 1.000f, 0.974f,
            0.968f, 0.970f, 0.962f, 0.947f, 0.908f, 0.874f, 0.871f, 0.866f, 0.844f, 0.827f,
            0.823f, 0.821f, 0.827f, 0.851f, 0.856f, 0.848f, 0.862f, 0.870f, 0.872f, 0.877f,
            0.872f, 0.875f, 0.900f, 0.912f, 0.911f, 0.926f, 0.936f, 0.949f, 0.962f, 0.950f,
            0.926f, 0.906f, 0.885f, 0.868f, 0.865f};

    public static int tableSize() { return LOUD.length; }

    public static float tableValue(int i) { return LOUD[Math.max(0, Math.min(LOUD.length - 1, i))]; }

    /** Loudness 0..1 of the scream file at {@code seconds} (linear between the 20 ms windows; 0 outside the file). */
    public static float loudness(float seconds) {
        if (seconds < 0.0F || seconds > SECONDS) return 0.0F;
        float x = seconds / STEP;
        int i = (int) x;
        if (i >= LOUD.length - 1) return LOUD[LOUD.length - 1];
        float f = x - i;
        return LOUD[i] + (LOUD[i + 1] - LOUD[i]) * f;
    }

    /** Same, in ticks since the transformation began (partial tick included). */
    public static float loudnessTicks(float ticks) { return loudness(ticks / 20.0F); }

    /** The loudness a few windows around {@code seconds} averaged, which is what the eye follows (the mouth, the shake). */
    public static float smoothLoudness(float seconds) {
        return 0.25F * loudness(seconds - 0.05F) + 0.5F * loudness(seconds) + 0.25F * loudness(seconds + 0.05F);
    }

    /** Tick (partial) of the peak. */
    public static float peakTick() { return PEAK_SECONDS * 20.0F; }

    /**
     * The sonic effects (screen warp, camera shake) hold the level of the sustained part of the scream through the last 140 ms of the file, because that
     * is the baked-in fade-out of the audio: the screaming does not stop there, it carries straight on in the chase loop, so the effect must not collapse
     * with the tail of the file but fade out gradually afterwards.
     */
    public static final float HOLD_SECONDS = 1.36F;

    /**
     * Strength 0..1 of the sonic effects (screen warp, camera shake) {@code ticks} after the activation: it follows the loudness of the
     * scream, is emphasised around the peak, holds the sustained level through the tail of the file, and afterwards decays smoothly to 0
     * over {@link #AFTERMATH_TICKS}.
     */
    public static float effectStrength(float ticks) {
        if (ticks < 0.0F) return 0.0F;
        float sec = ticks / 20.0F;
        if (ticks <= TICKS) {
            float l = smoothLoudness(Math.min(sec, HOLD_SECONDS));
            float peak = (float) Math.exp(-Math.pow((sec - PEAK_SECONDS) / 0.16F, 2.0));
            return Math.min(1.0F, l * (0.78F + 0.22F * peak));
        }
        float end = effectStrength(TICKS);
        float f = Math.min(1.0F, (ticks - TICKS) / AFTERMATH_TICKS);
        float s = 1.0F - f * f * (3.0F - 2.0F * f);
        return end * s;
    }
}
