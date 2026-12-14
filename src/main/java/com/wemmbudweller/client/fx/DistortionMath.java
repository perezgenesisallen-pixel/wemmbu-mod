package com.wemmbudweller.client.fx;

import com.wemmbudweller.client.face.FaceMotion;
import com.wemmbudweller.entity.berserk.BerserkScream;
import com.wemmbudweller.entity.berserk.BerserkState;

/**
 * The maths of the Berserker's sonic screen distortion (pure Java, no Minecraft classes, so it is tested offline).
 *
 * Everything is a function of the synced Berserker state, the time the state began, the world time and the distance to him, so every
 * client that is close enough sees the same pulses at the same moment (the pulses are hash-driven from the entity id, like the face).
 *
 * <ul>
 *   <li>the activation scream: follows the loudness of the audio file ({@link BerserkScream#effectStrength}), peaks with it and fades over 2.5 s afterwards;</li>
 *   <li>the chase: a faint steady shimmer plus an irregular ripple every second or so;</li>
 *   <li>attacks: a short shock at the impact tick (the Ground Pound hardest); the Rage Roar is a small second scream;</li>
 *   <li>distance: nothing at the configured radius, barely visible far away, visible ripples at medium range, strong warping close up and the maximum
 *   (plus a little extra) when he is on top of you.</li>
 * </ul>
 */
public final class DistortionMath {
    private DistortionMath() {}

    /** The result for one Berserker. */
    public static final class Out {
        /** warp strength 0..~1.6 after the distance fade (the player's own multipliers are applied by the caller) */
        public float strength;
        /** loudness 0..1 of the scream the pressure rings follow */
        public float loud;
        /** brief glitch burst 0..1 (always 0 with reduced flashing) */
        public float glitch;
        /** heat haze around his head and body, 0..1 */
        public float haze;
        /** the part of the strength that comes from the distance-free envelope (0..1), for tests */
        public float envelope;

        public void clear() { strength = loud = glitch = haze = envelope = 0.0F; }

        public void copyFrom(Out o) { strength = o.strength; loud = o.loud; glitch = o.glitch; haze = o.haze; envelope = o.envelope; }
    }

    private static float smooth(float x) {
        float c = x < 0.0F ? 0.0F : Math.min(x, 1.0F);
        return c * c * (3.0F - 2.0F * c);
    }

    /**
     * Distance factor: 0 at (and beyond) {@code radius}, easing in over the outermost 12% so there is no visible edge, then growing with the
     * distance covered: about 0.1 at three quarters of the radius (barely noticeable), 0.33 at half (visible ripples), 0.63 at a quarter
     * (stronger warping), and up to 1.35 closer than 8 blocks (maximum, for the intense screams).
     */
    public static float proximity(double dist, double radius) {
        if (radius <= 0.0 || dist >= radius) return 0.0F;
        float x = (float) (1.0 - Math.max(0.0, dist) / radius);
        float curve = (float) Math.pow(x, 1.6);
        float edge = smooth(x / 0.12F);
        float very = 1.0F + 0.35F * smooth((float) ((8.0 - dist) / 6.0));
        return curve * edge * very;
    }

    /** Irregular ripple 0..1 during the chase: roughly every second, hash-driven so all clients agree. */
    public static float chaseRipple(double now, long id) {
        long b = (long) Math.floor(now / 50.0);
        float best = 0.0F;
        for (long bb = b - 1; bb <= b; bb++) {
            if (FaceMotion.hash(id, bb * 11 + 1) > 0.72) continue;
            double start = FaceMotion.hash(id, bb * 11 + 2) * 32.0;
            double dur = 10.0 + FaceMotion.hash(id, bb * 11 + 3) * 10.0;
            double l = now - bb * 50.0 - start;
            if (l < 0.0 || l > dur) continue;
            float amp = 0.55F + 0.45F * (float) FaceMotion.hash(id, bb * 11 + 4);
            float s = (float) Math.sin(Math.PI * l / dur);
            best = Math.max(best, amp * s * s);
        }
        return best;
    }

    /**
     * @param state          {@link BerserkState} id (0 = not berserk: no effect at all)
     * @param bt             ticks since the current state began (partial tick included)
     * @param sinceTransform ticks since the activation scream began, or -1 when this client did not see it
     * @param dist           distance from the camera to his head (blocks)
     * @param radius         configured radius (blocks); nothing is drawn beyond it
     * @param id             entity id (seeds the pulses)
     * @param now            world game time + partial tick
     * @param reduceFlash    accessibility: no glitch bursts, softer pulses
     */
    public static void compute(Out o, int state, float bt, float sinceTransform, double dist, double radius, long id, double now, boolean reduceFlash) {
        o.clear();
        BerserkState st = BerserkState.byId(state);
        if (st == BerserkState.NONE) return;
        float prox = proximity(dist, radius);
        if (prox <= 0.0F) return;

        // ---- the envelope (distance free)
        float env = 0.0F, loud = 0.0F;
        if (sinceTransform >= 0.0F && sinceTransform < BerserkScream.TICKS + BerserkScream.AFTERMATH_TICKS) {
            env = BerserkScream.effectStrength(sinceTransform);
            if (sinceTransform <= BerserkScream.TICKS) loud = BerserkScream.smoothLoudness(sinceTransform / 20.0F);
        }
        if (st.chaseScream) {
            float rp = chaseRipple(now, id) * (reduceFlash ? 0.6F : 1.0F);
            env = Math.max(env, 0.14F + 0.70F * rp);
            loud = Math.max(loud, 0.65F * rp);
        } else if (st == BerserkState.RAGE_ROAR) {
            float k = (float) Math.sin(Math.PI * Math.max(0.0F, Math.min(1.0F, bt / st.duration)));
            k *= k;
            env = Math.max(env, 0.75F * k);
            loud = Math.max(loud, 0.85F * k);
        } else if (st.impact >= 0) {
            float u = bt - st.impact;
            if (u >= -1.0F && u < 16.0F) {
                float pulse = (st == BerserkState.GROUND_POUND ? 0.95F : 0.55F) * (float) Math.exp(-Math.max(0.0F, u) / 4.5F);
                env = Math.max(env, pulse * (reduceFlash ? 0.7F : 1.0F));
                loud = Math.max(loud, 0.8F * pulse);
            }
        }
        if (env < 0.05F) env = 0.05F;        // he is still screaming inside: a faint shimmer around him whatever he is doing
        o.envelope = env;
        o.strength = Math.min(1.6F, env * prox);
        o.loud = Math.min(1.0F, loud);
        o.haze = Math.min(1.0F, (0.25F + 0.75F * env) * smooth(prox * 2.0F));

        // ---- glitch bursts: a new decision every 4 ticks, more likely the louder it is
        if (!reduceFlash) {
            long bucket = (long) Math.floor(now / 4.0);
            double r = FaceMotion.hash(id, bucket * 3 + 71);
            float chance = 0.08F + 0.5F * env;
            if (r < chance && o.strength > 0.05F) o.glitch = Math.min(1.0F, env * (0.6F + 0.4F * (float) FaceMotion.hash(id, bucket * 3 + 72)) * 1.2F);
        }
    }
}
