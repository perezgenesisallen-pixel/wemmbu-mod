package com.wemmbudweller.client.face;

import com.wemmbudweller.entity.ability.BerserkFace;

/**
 * The brain of Wemmbu's animated face (pure maths, no Minecraft classes, so it can be tested offline).
 *
 * Every client feeds it the same synced inputs (AI state + the world time the state began, hunt start, attack tick,
 * despawn fade) plus a world-time stamp, and all random-looking events (blinks, flickers, spasms, the rare "eyes
 * go black" event) are hash-driven from that world time and the entity id, so every player sees the same face at the
 * same moment. Only the gaze is client-local: the eyes follow the nearest player.
 *
 * The result is smoothed per parameter (fast to rise, slow to fall) so expressions blend instead of switching.
 */
public final class FaceMotion {
    public static final int STALKING = 0, HIDING = 1, WATCHING = 2, PERIPHERAL = 3, VANISHED = 4, HUNTING = 5;

    private static final int[] NONE = new int[0];

    /** Inputs for one frame. */
    public static final class In {
        public long id;
        /** world game time + partial tick (identical on every client) */
        public double now;
        /** ticks since the current AI state began */
        public double sinceState;
        /** ticks since the hunt began, or -1 */
        public double sinceHunt = -1;
        public int state;
        public boolean hunting, glitch, twitch, missed;
        /** attack tick (with partial) or -1 */
        public float atk = -1;
        public int[] impacts = NONE, swings = NONE;
        /** 0..1 despawn / death darkening */
        public float fade;
        public boolean playerNear;
        /** direction to the nearest player relative to the head: yaw (+ = toward the entity's right) and pitch (+ = down), degrees */
        public float gazeYawDeg, gazePitchDeg;
        /**
         * Berserker Fury Mode (from the synced state and the pose): the rage expression 0..1, the mouth stretch (0 closed, 1 wide, 1.35 extreme, it follows the
         * loudness of the scream), how much of that stretch fits in front of the chest for the painted mouth and for the jaw (0..1), and the 50% red-eye roll.
         */
        public float rage, mouth, mouthReach = 1.0F, jawReach = 1.0F;
        public boolean redEyes;
    }

    /** The current facial pose. All 0..1 unless noted. */
    public static final class Face {
        public float grin, open, brow, corrupt, socket, glow, darken, glitch, black, distort, aggr, asym;
        /** eyelid closure of the entity's right eye (model -x) and left eye (model +x) */
        public float blinkR, blinkL;
        public float pupilR = 1.0F, pupilL = 1.0F;
        /** gaze, -1..1: +x = toward the entity's right, +y = down */
        public float gazeX, gazeY;
        public float flicker = 1.0F;
        public int variant;
        /** jaw rotation for the 3D model, radians */
        public float jaw;
        /** Berserker: rage expression 0..1 (smoothed), red-eye blend 0..1, and the stretch (0..1, already limited by the chest) of the painted mouth and of the jaw */
        public float rage, red, mouthStretch, jawStretch;
        /** Berserker jaw: how far it hangs below its rest position (px), its x scale and its extra tilt (rad) */
        public float jawDrop, jawWidth = 1.0F, jawTilt;
    }

    private final Face f = new Face();
    private double last = Double.NaN;
    private float sOpen, sBrow, sGlow;   // smoothed values, kept apart from the outputs that get extra layers added on top
    private float sStretch, sMouthReach = 1.0F, sJawReach = 1.0F;   // Berserker mouth: smoothed stretch and chest clearance

    // ------------------------------------------------------------------------------------------ utilities
    public static double hash(long id, long k) {
        long x = id * 0x9E3779B97F4A7C15L + k * 0xC2B2AE3D27D4EB4FL;
        x ^= x >>> 33;
        x *= 0xFF51AFD7ED558CCDL;
        x ^= x >>> 33;
        x *= 0xC4CEB9FE1A85EC53L;
        x ^= x >>> 33;
        return (x >>> 11) * (1.0 / (1L << 53));
    }

    static float sm(double v) {
        double c = v < 0 ? 0 : (v > 1 ? 1 : v);
        return (float) (c * c * (3.0 - 2.0 * c));
    }

    static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }

    private static float approach(float v, float target, float up, float down, double dt) {
        float rate = target > v ? up : down;
        float k = (float) (1.0 - Math.exp(-rate * dt));
        return v + (target - v) * k;
    }

    /** 0..1 pulse for an event window [start, start+dur) with soft edges of {@code edge} ticks. */
    private static float window(double t, double start, double dur, double edgeIn, double edgeOut) {
        double l = t - start;
        if (l < 0 || l > dur) return 0.0F;
        float a = edgeIn <= 0 ? 1.0F : sm(l / edgeIn);
        float b = edgeOut <= 0 ? 1.0F : sm((dur - l) / edgeOut);
        return Math.min(a, b);
    }

    // ------------------------------------------------------------------------------------------ events
    /** Eyelid closure 0..1. Irregular: sometimes slow, sometimes only one eye, sometimes a quick double blink. */
    static float blink(double now, long id, int eye, double chance) {
        if (chance <= 0) return 0.0F;
        long b = (long) Math.floor(now / 40.0);
        double local0 = now - b * 40.0;
        float best = 0.0F;
        for (long bb = b - 1; bb <= b; bb++) {          // the previous bucket may still be finishing a slow blink
            if (hash(id, bb * 7 + 11) >= chance) continue;
            double start = hash(id, bb * 7 + 12) * 33.0 + (eye == 0 ? 0.0 : Math.floor(hash(id, bb * 7 + 13) * 3.0));
            boolean slow = hash(id, bb * 7 + 14) < 0.14;
            boolean oneEye = hash(id, bb * 7 + 15) < 0.07 && eye == 1;
            if (oneEye) continue;
            double dur = slow ? 10.0 : 4.0;
            double t = now - bb * 40.0;
            double l = t - start;
            if (l >= 0 && l < dur) best = Math.max(best, (float) Math.sin(Math.PI * l / dur));
            if (!slow && hash(id, bb * 7 + 16) < 0.12) {   // double blink
                double l2 = t - (start + dur + 2.0);
                if (l2 >= 0 && l2 < dur) best = Math.max(best, (float) Math.sin(Math.PI * l2 / dur));
            }
        }
        return best;
    }

    /** The rare event where both eyes disappear into complete darkness. Returns the blackout amount; the pair is variant. */
    static float blackout(double now, long id) {
        long b = (long) Math.floor(now / 1500.0);
        float best = 0.0F;
        for (long bb = b - 1; bb <= b; bb++) {
            if (hash(id, bb * 13 + 1) >= 0.45) continue;
            double start = 120.0 + hash(id, bb * 13 + 2) * 1000.0;
            double dur = 34.0 + hash(id, bb * 13 + 3) * 40.0;
            best = Math.max(best, window(now - bb * 1500.0, start, dur, 4.0, 12.0));
        }
        return best;
    }

    /** After a blackout the eyes return with a different expression, which relaxes back to normal after about 45 seconds. */
    static int variant(double now, long id) {
        long b = (long) Math.floor(now / 1500.0);
        for (long bb = b; bb >= b - 2; bb--) {
            if (hash(id, bb * 13 + 1) >= 0.45) continue;
            double start = 120.0 + hash(id, bb * 13 + 2) * 1000.0;
            double dur = 34.0 + hash(id, bb * 13 + 3) * 40.0;
            double since = now - bb * 1500.0 - (start + dur * 0.5);   // the new look appears while the eyes are still black
            if (since < 0) continue;
            return since < 900.0 ? 1 + (int) (hash(id, bb * 13 + 9) * 3.0) % 3 : 0;
        }
        return 0;
    }

    // ------------------------------------------------------------------------------------------ update
    public Face update(In in) {
        double now = in.now;
        if (!Double.isNaN(last) && now == last) return f;
        boolean snap = Double.isNaN(last) || now < last - 1.0 || now - last > 40.0;
        double dt = snap ? 1000.0 : Math.min(4.0, now - last);
        last = now;

        long id = in.id;
        int st = in.state;
        boolean hunting = in.hunting && st != VANISHED;
        boolean attacking = in.atk >= 0;
        double sinceState = Math.max(0.0, in.sinceState);
        float breathe = (float) (0.5 + 0.5 * Math.sin(now * 0.065 + hash(id, 1) * 6.283));

        // ---- baseline: the recognisable Wemmbu face with subtle distortion
        float tGrin = 0.05F, tOpen = 0.02F, tBrow = 0.0F, tCorr = 0.10F, tSock = 0.38F, tGlow = 0.0F, tAggr = 0.0F, tPupil = 1.0F;
        switch (st) {
            case STALKING -> { tGrin = 0.05F + 0.30F * sm(sinceState / 1500.0); tSock = 0.60F; tGlow = 0.22F; tCorr = 0.16F; tPupil = 0.9F; }
            case WATCHING -> { tGrin = 0.07F + 0.80F * sm(sinceState / 1100.0); tSock = 0.80F; tGlow = 0.38F; tCorr = 0.26F; tPupil = 0.85F; }
            case PERIPHERAL -> { tSock = 0.50F; tGlow = 0.18F; tCorr = 0.14F; }
            case HIDING -> { tSock = 0.45F; tGlow = 0.10F; }
            default -> { }
        }

        // ---- hunting: awakening (corruption creeps in, mouth slowly opens during the roar), then the wide grin
        if (hunting) {
            double t = in.sinceHunt >= 0 ? in.sinceHunt : sinceState;
            tCorr = 0.25F + 0.65F * sm(t / 110.0);
            float openPhase = sm(t / 60.0) * (1.0F - sm((t - 70.0) / 60.0));
            tOpen = 0.04F + 0.72F * openPhase;
            tGrin = sm((t - 40.0) / 90.0) * 1.0F + 0.15F * sm((t - 250.0) / 1500.0);   // keeps creeping wider the longer the hunt lasts
            tSock = 0.95F;
            tGlow = 0.80F + 0.20F * sm(t / 110.0);
            tAggr = sm(t / 50.0);
            tBrow = 0.65F * tAggr;
            tPupil = 1.12F;
        }

        // ---- attacks: a sudden aggressive distortion around every swing / impact, easing off through the recovery
        float tDistort = 0.0F;
        if (attacking) {
            tDistort = 0.45F;
            for (int s : in.swings) if (in.atk >= s - 3 && in.atk <= s + 8) tDistort = 1.0F;
            for (int s : in.impacts) if (in.atk >= s - 3 && in.atk <= s + 6) tDistort = 1.0F;
            if (in.missed) tDistort = 0.8F;
        }

        // ---- Berserker rage: a permanent furious expression, the screaming mouth takes the place of the grin
        float rageT = clamp(in.rage, 0.0F, 1.0F);
        if (rageT > 0.0F) {
            tGrin *= 1.0F - rageT;
            tOpen *= 1.0F - rageT;
            tBrow += (1.0F - tBrow) * rageT;
            tCorr += (0.92F - tCorr) * rageT;
            tSock += (1.0F - tSock) * rageT;
            tGlow += (1.0F - tGlow) * rageT;
            tAggr += (1.0F - tAggr) * rageT;
            tPupil += (1.30F - tPupil) * rageT;
            tDistort = Math.max(tDistort, rageT * clamp((in.mouth - 0.7F) / 0.6F, 0.0F, 1.0F));   // the loud parts of a scream twist the whole face
        }

        // ---- rare, short "spasm" expression changes
        long sb = (long) Math.floor(now / 640.0);
        float spasm = 0.0F;
        int spasmType = 0;
        for (long bb = sb - 1; bb <= sb; bb++) {
            double chance = (st == STALKING || st == WATCHING || hunting) ? 0.35 : 0.15;
            if (hash(id, bb * 19 + 1) >= chance) continue;
            float w = window(now - bb * 640.0, 60.0 + hash(id, bb * 19 + 2) * 500.0, 7.0, 0.0, 2.0);
            if (w > spasm) { spasm = w; spasmType = (int) (hash(id, bb * 19 + 3) * 3.0); }
        }
        float rateBoost = spasm > 0 ? 4.0F : 1.0F;
        if (spasm > 0) {
            switch (spasmType) {
                case 0 -> { tGrin += 0.45F; tOpen += 0.10F; }
                case 1 -> { tOpen += 0.55F; tGrin -= 0.20F; }
                default -> { tPupil *= 1.7F; tSock += 0.30F; }
            }
        }

        // ---- breathing
        tGrin += 0.018F * (breathe - 0.5F) * 2.0F;
        tOpen += 0.035F * breathe;

        // ---- smoothing: quick to react, slow to relax (recovery)
        f.grin = snap ? tGrin : approach(f.grin, tGrin, 0.07F * rateBoost + (hunting ? 0.05F : 0.0F), 0.03F, dt);
        sOpen = snap ? tOpen : approach(sOpen, tOpen, 0.10F * rateBoost, 0.07F, dt);
        sBrow = snap ? tBrow : approach(sBrow, tBrow, 0.25F, 0.05F, dt);
        f.corrupt = snap ? tCorr : approach(f.corrupt, tCorr, 0.02F, 0.012F, dt);
        f.socket = snap ? tSock : approach(f.socket, tSock, 0.05F * rateBoost, 0.04F, dt);
        sGlow = snap ? tGlow : approach(sGlow, tGlow, 0.08F, 0.05F, dt);
        f.aggr = snap ? tAggr : approach(f.aggr, tAggr, 0.15F, 0.04F, dt);
        f.distort = snap ? tDistort : approach(f.distort, tDistort, 0.7F, 0.07F, dt);
        float pupilT = tPupil * (1.0F + 0.45F * f.distort);
        f.pupilR = snap ? pupilT : approach(f.pupilR, pupilT, 0.3F, 0.1F, dt);
        f.pupilL = f.pupilR * 0.9F;

        // distortion layers on top of the smoothed expression
        f.open = clamp(sOpen + 0.9F * f.distort, 0.0F, 1.0F);
        f.brow = clamp(sBrow + 0.6F * f.distort, 0.0F, 1.0F);
        float glowNow = clamp(sGlow + 0.25F * f.distort, 0.0F, 1.0F);
        f.asym = 0.25F + 0.6F * f.distort + 0.12F * (float) Math.sin(now * 0.02 + hash(id, 4) * 6.0);

        // ---- darkness (despawn / death)
        f.darken = in.fade;

        // ---- glitch: forced during glitch bursts, plus a rare spontaneous one
        float gl = in.glitch ? 1.0F : 0.0F;
        long gb = (long) Math.floor(now / 520.0);
        for (long bb = gb - 1; bb <= gb; bb++) {
            if (hash(id, bb * 17 + 3) >= 0.22) continue;
            gl = Math.max(gl, 0.6F * window(now - bb * 520.0, 60.0 + hash(id, bb * 17 + 4) * 380.0, 5.0 + hash(id, bb * 17 + 5) * 4.0, 0.0, 0.0));
        }
        f.glitch = gl;

        // ---- Berserker: the rage blend and the red eyes (50% roll); while enraged the eyes never black out, change shape or flicker away
        f.rage = snap ? rageT : approach(f.rage, rageT, 0.30F, 0.09F, dt);                 // in over ~8 ticks, back to the normal face over ~20
        float redT = in.redEyes && rageT > 0.0F ? 1.0F : 0.0F;
        f.red = snap ? redT : approach(f.red, redT, 0.30F, 0.06F, dt);
        // ---- eyes: blackout event, variant, blinking, flicker
        f.black = blackout(now, id) * (1.0F - f.rage);
        f.variant = f.rage > 0.5F ? 0 : variant(now, id);
        boolean stareWin = false;
        long stb = (long) Math.floor(now / 240.0);
        for (long bb = stb - 1; bb <= stb; bb++) {
            double p = (st == STALKING || st == WATCHING) ? 0.55 : 0.18;
            if (hash(id, bb * 23 + 1) >= p) continue;
            if (window(now - bb * 240.0, 20.0 + hash(id, bb * 23 + 2) * 100.0, 60.0 + hash(id, bb * 23 + 3) * 50.0, 0.0, 0.0) > 0) stareWin = true;
        }
        boolean staring = hunting || stareWin;
        double blinkChance = hunting ? 0.0 : (staring ? 0.05 : (st == STALKING || st == WATCHING ? 0.30 : 0.55));
        f.blinkR = blink(now, id, 0, blinkChance);
        f.blinkL = blink(now, id, 1, blinkChance);
        if (in.twitch) { f.blinkR = Math.max(f.blinkR, 0.7F * (float) hash(id, (long) now)); }

        long fb = (long) Math.floor(now / 50.0);
        float flick = 1.0F;
        for (long bb = fb - 1; bb <= fb; bb++) {
            double p = (hunting || st == WATCHING || st == STALKING) ? 0.07 : 0.03;
            if (hash(id, bb * 29 + 1) >= p) continue;
            double l = now - bb * 50.0 - hash(id, bb * 29 + 2) * 44.0;
            if (l >= 0 && l < 3.0) flick = ((int) l % 2 == 0) ? 0.08F : 0.45F;
        }
        if (in.glitch && ((long) now % 4) < 2) flick = Math.min(flick, 0.15F);
        f.flicker = flick + (1.0F - flick) * f.red;                                  // red eyes burn steadily
        f.glow = glowNow * (1.0F - f.black) * (1.0F - f.darken) * (staring && !hunting ? 1.2F : 1.0F);
        f.glow = clamp(f.glow, 0.0F, 1.0F);

        // ---- gaze: slow, hold-and-jump drifting normally, locked on the player during stares and hunts
        long seg = (long) Math.floor(now / ((st == STALKING || st == WATCHING) ? 55.0 : 30.0));
        float nx = (float) (hash(id, seg * 5 + 1) * 2.0 - 1.0) * 0.55F;
        float ny = (float) (hash(id, seg * 5 + 2) * 2.0 - 1.0) * 0.35F;
        float gx0 = clamp(in.gazeYawDeg / 50.0F, -1.0F, 1.0F), gy0 = clamp(in.gazePitchDeg / 35.0F, -1.0F, 1.0F);
        float tgx, tgy;
        if (in.playerNear) {
            if (staring) { tgx = gx0; tgy = gy0; } else { tgx = gx0 * 0.6F + nx * 0.7F; tgy = gy0 * 0.6F + ny * 0.7F; }
        } else { tgx = nx; tgy = ny; }
        float rate = hunting ? 0.35F : (staring ? 0.22F : ((st == STALKING || st == WATCHING) ? 0.035F : 0.10F));
        f.gazeX = snap ? tgx : approach(f.gazeX, tgx, rate, rate, dt);
        f.gazeY = snap ? tgy : approach(f.gazeY, tgy, rate, rate, dt);

        // ---- Berserker: red eyes, rage blend and the screaming mouth
        float stretchT = clamp(in.mouth / 1.15F, 0.0F, 1.0F);                              // the chase (1.0) is nearly full, a scream peak (1.15+) is full
        sStretch = snap ? stretchT : approach(sStretch, stretchT, 0.90F, 0.35F, dt);       // follows the loudness closely
        float mr = clamp(in.mouthReach, 0.0F, 1.0F), jr = clamp(in.jawReach, 0.0F, 1.0F);
        // what the chest allows is taken at once when the pose needs it and given back gently, so nothing ever clips
        sMouthReach = snap || mr < sMouthReach ? mr : approach(sMouthReach, mr, 0.25F, 0.25F, dt);
        sJawReach = snap || jr < sJawReach ? jr : approach(sJawReach, jr, 0.25F, 0.25F, dt);
        f.mouthStretch = Math.min(sStretch, sMouthReach) * f.rage;
        f.jawStretch = Math.min(sStretch, sJawReach) * f.rage;
        f.jawDrop = BerserkFace.jawDrop(f.jawStretch);
        f.jawWidth = BerserkFace.jawWidth(f.jawStretch);
        f.jawTilt = BerserkFace.jawTilt(f.jawStretch);

        // ---- jaw of the 3D model follows the mouth
        float jawNormal = 0.02F + 0.62F * f.open + 0.015F * breathe;
        f.jaw = jawNormal + (0.04F + f.jawTilt - jawNormal) * f.rage;
        return f;
    }

    public Face current() { return f; }
}
