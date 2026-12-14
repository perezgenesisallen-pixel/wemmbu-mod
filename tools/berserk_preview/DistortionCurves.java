import com.wemmbudweller.client.fx.DistortionMath;
import com.wemmbudweller.entity.berserk.BerserkScream;
import com.wemmbudweller.entity.berserk.BerserkState;

/**
 * Offline checks of the screen-distortion maths (pure Java): the timeline of the activation scream against the loudness of the audio file, the distance tiers,
 * the fade to exactly zero at the radius, the immediate stop when the mode ends, reduced flashing, the chase ripples and the attack pulses.
 * Exit code 1 when any check fails.
 */
public final class DistortionCurves {
    static int failures;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "  ok    " : "  FAIL  ") + what);
        if (!ok) failures++;
    }

    public static void main(String[] a) {
        final double R = 40.0;
        final long ID = 4711;
        DistortionMath.Out o = new DistortionMath.Out();

        System.out.println("== distance tiers (radius 40): proximity factor");
        double[] ds = {45, 40, 39.5, 38, 35, 30, 25, 20, 15, 10, 8, 6, 4, 2, 0.5};
        StringBuilder sb = new StringBuilder();
        float prev = -1;
        boolean mono = true;
        for (double d : ds) {
            float p = DistortionMath.proximity(d, R);
            sb.append(String.format("  d=%4.1f -> %.3f%n", d, p));
            if (prev >= 0 && p + 1e-6 < prev) mono = false;
            prev = p;
        }
        System.out.print(sb);
        check(mono, "proximity never decreases as he gets closer");
        check(DistortionMath.proximity(40.0, R) == 0.0F && DistortionMath.proximity(41.0, R) == 0.0F && DistortionMath.proximity(1000, R) == 0.0F, "exactly 0 at and beyond the radius");
        check(DistortionMath.proximity(30, R) < 0.15F, "far (30 of 40 blocks): barely noticeable (< 0.15)");
        float med = DistortionMath.proximity(20, R), close = DistortionMath.proximity(10, R), very = DistortionMath.proximity(3, R);
        check(med > 0.25F && med < 0.45F, "medium (20 blocks): visible ripples (" + med + ")");
        check(close > 0.5F && close < 0.8F, "close (10 blocks): stronger warping (" + close + ")");
        check(very > 1.0F, "very close (3 blocks): maximum, above 1 (" + very + ")");
        check(DistortionMath.proximity(0.0, R) < 1.4F, "never beyond 1.4 even inside him");
        check(DistortionMath.proximity(39.9, R) < 0.01F, "no visible edge: < 0.01 within 0.1 blocks of the radius");
        check(DistortionMath.proximity(5, 0.0) == 0.0F && DistortionMath.proximity(5, -3.0) == 0.0F, "radius 0 (or negative) switches the effect off");

        System.out.println("== state NONE and out of range are exactly zero");
        boolean zero = true;
        for (int t = 0; t < 200; t++) {
            DistortionMath.compute(o, BerserkState.NONE.id, t, t, 2.0, R, ID, 1000 + t, false);
            if (o.strength != 0 || o.loud != 0 || o.glitch != 0 || o.haze != 0) zero = false;
        }
        check(zero, "mode ended (state NONE) -> strength, loudness, glitch and haze are all 0 on the very first frame, even right next to him and mid-aftermath");
        zero = true;
        for (BerserkState st : BerserkState.values()) {
            for (int t = 0; t < 120; t++) {
                DistortionMath.compute(o, st.id, t, t, R, R, ID, 5000 + t, false);
                if (o.strength != 0 || o.glitch != 0 || o.haze != 0) zero = false;
                DistortionMath.compute(o, st.id, t, t, R + 30.0, R, ID, 5000 + t, false);
                if (o.strength != 0 || o.glitch != 0 || o.haze != 0) zero = false;
            }
        }
        check(zero, "at or beyond the radius every state gives exactly 0");

        System.out.println("== activation scream timeline (distance free envelope and loudness)");
        float bestEnv = 0, bestTick = 0, bestLoudTick = 0, bestLoud = 0;
        for (float t = 0; t <= 30.0F; t += 0.05F) {
            DistortionMath.compute(o, BerserkState.TRANSFORM.id, t, t, 5.0, R, ID, 9000 + t, true);
            if (o.envelope > bestEnv) { bestEnv = o.envelope; bestTick = t; }
            if (o.loud > bestLoud) { bestLoud = o.loud; bestLoudTick = t; }
        }
        System.out.printf("  envelope peak %.3f at tick %.2f (%.3f s); loudness peak %.3f at tick %.2f; file peak at %.2f s = tick %.2f%n", bestEnv, bestTick, bestTick / 20, bestLoud, bestLoudTick, BerserkScream.PEAK_SECONDS, BerserkScream.peakTick());
        check(Math.abs(bestTick - BerserkScream.peakTick()) <= 2.0F, "the strongest distortion falls within 2 ticks of the loudest moment of the scream file");
        check(bestEnv >= 0.95F, "the peak reaches (almost) the full envelope (>= 0.95, the 100 ms smoothing takes the last few percent off the 20 ms peak window)");
        DistortionMath.compute(o, BerserkState.TRANSFORM.id, 0.0F, 0.0F, 5.0, R, ID, 9000, true);
        float start = o.envelope;
        check(start < 0.2F, "it starts from (almost) nothing on the first tick (" + start + ")");
        float[] early = new float[4];
        for (int i = 0; i < 4; i++) { DistortionMath.compute(o, BerserkState.TRANSFORM.id, i, i, 5.0, R, ID, 9000 + i, true); early[i] = o.envelope; }
        check(early[0] < early[1] && early[1] < early[2], "fast onset: rises over the first ticks (" + early[0] + ", " + early[1] + ", " + early[2] + ")");

        System.out.println("  tick | strength at 2 / 6 / 10 / 20 / 30 blocks | loud | glitch(first id) ");
        int[] showDist = {2, 6, 10, 20, 30};
        for (int t = 0; t <= 80; t += (t < 30 ? 2 : 5)) {
            StringBuilder row = new StringBuilder(String.format("  %4d |", t));
            float loud = 0, gl = 0;
            for (int d : showDist) {
                DistortionMath.compute(o, t < 30 ? BerserkState.TRANSFORM.id : BerserkState.CHASE.id, t < 30 ? t : t - 30, t, d, R, ID, 9000 + t, false);
                row.append(String.format(" %5.3f", o.strength));
                if (d == 6) { loud = o.loud; gl = o.glitch; }
            }
            System.out.println(row + String.format(" | %4.2f | %4.2f", loud, gl));
        }

        System.out.println("== aftermath after the transformation fades smoothly");
        boolean falling = true;
        float last = 99;
        for (int t = 30; t <= 80; t++) {
            DistortionMath.compute(o, BerserkState.CHASE.id, t - 30, t, 5.0, R, ID, 9000 + t, true);
            float e = o.envelope;
            // the chase ripple may lift the envelope again, compare the scream part only
            float scream = BerserkScream.effectStrength(t);
            if (scream > last + 1e-6F) falling = false;
            last = scream;
        }
        check(falling, "scream part is monotonically falling from tick 30 to tick 80");
        check(BerserkScream.effectStrength(80) == 0.0F && BerserkScream.effectStrength(200) == 0.0F, "scream part is exactly 0 from tick 80 on");
        check(BerserkScream.effectStrength(30) > 0.6F, "the baked-in fade-out of the file does not collapse the effect: strength at tick 30 is still high (" + BerserkScream.effectStrength(30) + ")");
        float e29 = BerserkScream.effectStrength(29.9F), e30 = BerserkScream.effectStrength(30.0F), e31 = BerserkScream.effectStrength(30.1F);
        check(Math.abs(e29 - e30) < 0.05F && Math.abs(e31 - e30) < 0.05F, "continuous across the hand-over to the chase (" + e29 + ", " + e30 + ", " + e31 + ")");

        System.out.println("== monotone in distance for every state and several times");
        boolean monoAll = true;
        for (BerserkState st : BerserkState.values()) {
            if (st == BerserkState.NONE) continue;
            for (float bt = 0; bt < 45; bt += 1.5F) {
                float lastS = -1;
                for (double d = R - 0.01; d >= 0.0; d -= 0.5) {
                    DistortionMath.compute(o, st.id, bt, bt + 3, d, R, ID, 777 + bt, false);
                    if (lastS >= 0 && o.strength + 1e-5F < lastS) monoAll = false;
                    lastS = o.strength;
                }
            }
        }
        check(monoAll, "strength never decreases as he comes closer (all states, 30 sample times)");

        System.out.println("== reduced flashing");
        int glitchOn = 0, glitchReduced = 0, buckets = 0;
        for (int t = 0; t < 4000; t++) {
            DistortionMath.compute(o, BerserkState.TRANSFORM.id, t % 30, t % 30, 4.0, R, ID + t % 7, 30000 + t, false);
            if (o.glitch > 0) glitchOn++;
            DistortionMath.compute(o, BerserkState.TRANSFORM.id, t % 30, t % 30, 4.0, R, ID + t % 7, 30000 + t, true);
            if (o.glitch > 0) glitchReduced++;
            buckets++;
        }
        System.out.printf("  glitch present in %.1f%% of ticks (normal) and %d ticks with reduced flashing%n", 100.0 * glitchOn / buckets, glitchReduced);
        check(glitchReduced == 0, "reduced flashing: never a glitch burst");
        check(glitchOn > 0, "normal: glitch bursts do happen during the scream");
        int chaseGlitch = 0;
        for (int t = 0; t < 4000; t++) {
            DistortionMath.compute(o, BerserkState.CHASE.id, 400, -1, 4.0, R, ID, 60000 + t, false);
            if (o.glitch > 0) chaseGlitch++;
        }
        System.out.printf("  glitch present in %.1f%% of chase ticks at 4 blocks%n", 100.0 * chaseGlitch / 4000);
        check(chaseGlitch > 0 && chaseGlitch < 4000 * 0.6, "chase: visual glitches are intermittent, not constant");

        System.out.println("== chase ripples (intermittent, deterministic)");
        long active = 0, total = 0, runs = 0;
        boolean inRun = false;
        float maxRp = 0;
        for (int t = 0; t < 20000; t++) {
            float rp = DistortionMath.chaseRipple(100000 + t, ID);
            if (rp > maxRp) maxRp = rp;
            boolean on = rp > 0.1F;
            if (on) active++;
            if (on && !inRun) runs++;
            inRun = on;
            total++;
        }
        System.out.printf("  ripple above 0.1 for %.1f%% of the time, %d ripples in %d s (one every %.1f s), strongest %.2f%n", 100.0 * active / total, runs, total / 20, total / 20.0 / Math.max(1, runs), maxRp);
        check(active > total * 0.08 && active < total * 0.45, "ripples come and go (between 8% and 45% of the chase)");
        check(maxRp > 0.7F && maxRp <= 1.0F, "the strongest ripples reach 0.7..1.0");
        boolean det = true;
        for (int t = 0; t < 500; t++) if (DistortionMath.chaseRipple(123456.25 + t, 99) != DistortionMath.chaseRipple(123456.25 + t, 99)) det = false;
        check(det, "same entity + same world time -> same ripple on every client");
        DistortionMath.compute(o, BerserkState.CHASE.id, 400, -1, 6.0, R, ID, 100000, false);
        float calmEnv = Float.MAX_VALUE, rippleEnv = 0;
        for (int t = 0; t < 2000; t++) {
            DistortionMath.compute(o, BerserkState.CHASE.id, 400, -1, 6.0, R, ID, 100000 + t, false);
            calmEnv = Math.min(calmEnv, o.envelope);
            rippleEnv = Math.max(rippleEnv, o.envelope);
        }
        System.out.printf("  chase envelope between %.2f (calm) and %.2f (ripple peak) at 6 blocks%n", calmEnv, rippleEnv);
        check(calmEnv >= 0.05F && calmEnv < 0.25F && rippleEnv > 0.6F, "chase: faint shimmer between strong ripples");

        System.out.println("== attacks and roar (normal flashing)");
        DistortionMath.compute(o, BerserkState.GROUND_POUND.id, BerserkState.GROUND_POUND.impact, -1, 3.0, R, ID, 5, false);
        float pound = o.envelope;
        DistortionMath.compute(o, BerserkState.HEAVY_PUNCH.id, BerserkState.HEAVY_PUNCH.impact, -1, 3.0, R, ID, 5, false);
        float punch = o.envelope;
        DistortionMath.compute(o, BerserkState.HEAVY_PUNCH.id, 3, -1, 3.0, R, ID, 5, false);
        float before = o.envelope;
        DistortionMath.compute(o, BerserkState.HEAVY_PUNCH.id, BerserkState.HEAVY_PUNCH.impact + 12, -1, 3.0, R, ID, 5, false);
        float after = o.envelope;
        System.out.printf("  ground pound %.2f, punch %.2f at the impact tick; before the wind-up %.2f; 12 ticks later %.2f%n", pound, punch, before, after);
        check(pound > punch && punch > 0.4F, "ground pound shock is stronger than a punch, a punch is clearly visible");
        check(before <= 0.051F, "nothing but the faint shimmer before the impact");
        check(after < 0.2F, "the shock has died away 12 ticks after the impact");
        DistortionMath.compute(o, BerserkState.RAGE_ROAR.id, 15, -1, 3.0, R, ID, 5, false);
        float roar = o.envelope;
        DistortionMath.compute(o, BerserkState.RAGE_ROAR.id, 0, -1, 3.0, R, ID, 5, false);
        float roar0 = o.envelope;
        System.out.printf("  rage roar peak %.2f, at its start %.2f%n", roar, roar0);
        check(roar > 0.6F && roar0 < 0.1F, "rage roar swells to a peak in its middle and starts and ends quietly");
        DistortionMath.compute(o, BerserkState.STARE.id, 20, -1, 3.0, R, ID, 5, false);
        check(o.envelope <= 0.051F, "the stare only keeps the faint shimmer");

        System.out.println(failures == 0 ? "ALL CHECKS PASSED" : failures + " CHECK(S) FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
