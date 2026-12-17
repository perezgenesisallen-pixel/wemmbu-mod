package com.wemmbudweller.entity.ability;

import com.wemmbudweller.entity.ability.DwellerMotion.In;
import com.wemmbudweller.entity.ability.DwellerMotion.Out;

/**
 * Pure maths for the fishing-rod ability poses (shared by the client model, the server's rod-tip helper and the offline checks).
 * Every phase is a function of the ticks since the phase began ({@code rodT}); {@link DwellerMotion} turns the result into the right arm
 * (the rod runs through the fist along {@code dir}, exactly like the spears), and {@link #applyBody} adds the body: spine lean, head,
 * braced legs, the left hand on the reel. A replaced phase is blended out over a few ticks ({@code rodBlend}) so nothing ever snaps.
 *
 * Phases: CAST (raise, hold with a shiver, whip, follow-through), WAIT (rod out, line paying out), HOOKED (heavy resistance: he throws his
 * weight backwards and braces), REEL (repeated pulls of the rod toward himself), MISS (failed cast: the line is hauled back), RELEASE
 * (rod flicked up as the line goes slack). Model space: +x = his left, +y = down, forward = -z.
 */
public final class RodPose {
    private RodPose() {}

    public static final int NONE = 0, EQUIP = 1, CAST = 2, WAIT = 3, HOOKED = 4, REEL = 5, MISS = 6, RELEASE = 7, UNEQUIP = 8;

    /** Ticks: the throw leaves the hand at CAST_RELEASE; one reel stroke is REEL_CYCLE ticks; the hooked phase is the first heavy resistance. */
    public static final int CAST_TICKS = 24, CAST_RELEASE = 14, HOOKED_TICKS = 14, REEL_CYCLE = 16, MISS_TICKS = 24, RELEASE_TICKS = 14, MISS_CYCLE = 12;

    /** Rod length (model px) from the grip: the tip (where the line starts) and the butt. Must match {@code RodModels}. */
    public static final double TIP = 46, BUTT = -10;

    // channels
    private static final int A0 = 0, A1 = 1, A2 = 2, A3 = 3, D0 = 4, D1 = 5, D2 = 6, CHX = 7, WAX = 8, PEX = 9, HDX = 10, HDY = 11, HDZ = 12, CHZ = 13, PEZ = 14,
            WAY = 15, NKX = 16, RHP = 17, LHP = 18, RKN = 19, LKN = 20, JAW = 21, LAX = 22, LAZ = 23, LEL = 24, TRM = 25, CRK = 26, N = 27;
    private static final String[] NAMES = {"A0", "A1", "A2", "A3", "D0", "D1", "D2", "CHX", "WAX", "PEX", "HDX", "HDY", "HDZ", "CHZ", "PEZ", "WAY", "NKX", "RHP", "LHP", "RKN", "LKN",
            "JAW", "LAX", "LAZ", "LEL", "TRM", "CRK"};

    private static double[] p(String spec) {
        double[] v = new double[N];
        for (String part : spec.split(",")) {
            String[] kv = part.trim().split("=");
            int ch = -1;
            for (int i = 0; i < N; i++) if (NAMES[i].equals(kv[0])) ch = i;
            if (ch < 0) throw new IllegalArgumentException("unknown channel " + kv[0]);
            v[ch] = Double.parseDouble(kv[1]);
        }
        return v;
    }

    // key poses (arm = shoulder pitch in body space, yaw, elbow, roll; dir = rod tip direction)
    private static final double[] CARRY = p("A0=-0.30,A1=0,A2=-1.35,A3=0.09,D0=0.12,D1=-0.62,D2=-0.78");
    private static final double[] RAISE = p("A0=-2.50,A1=0.15,A2=-0.55,A3=0.10,D0=0.05,D1=-0.80,D2=0.60,CHX=-0.28,WAX=-0.10,PEX=-0.05,HDX=-0.10,HDY=0.25,HDZ=0.50,CHZ=-0.12,JAW=0.25,RHP=0.15,RKN=0.20,LAX=0.30,LAZ=-0.50");
    private static final double[] RAISE_FAR = p("A0=-2.68,A1=0.18,A2=-0.50,A3=0.10,D0=0.05,D1=-0.86,D2=0.50,CHX=-0.34,WAX=-0.12,PEX=-0.06,HDX=-0.14,HDY=0.30,HDZ=0.58,CHZ=-0.14,JAW=0.35,RHP=0.18,RKN=0.24,LAX=0.35,LAZ=-0.55,TRM=0.05");
    private static final double[] WHIP = p("A0=-0.85,A1=0,A2=-0.12,A3=-0.05,D0=0,D1=-0.22,D2=-0.975,CHX=0.38,WAX=0.15,PEX=0.08,HDX=0.25,HDZ=0.15,CHZ=0.06,JAW=0.15,RHP=0.30,LHP=-0.45,RKN=0.30,LKN=0.35,LAX=0.60,LAZ=-0.20");
    private static final double[] WAIT_P = p("A0=-1.05,A1=0,A2=-0.40,A3=0,D0=0,D1=-0.30,D2=-0.95,CHX=0.12,HDX=0.10,HDZ=0.22,RKN=0.10,LKN=0.10,TRM=0.012");
    private static final double[] BRACE = p("A0=-0.75,A1=0,A2=-0.55,A3=0,D0=0,D1=-0.12,D2=-0.99,CHX=-0.40,WAX=-0.18,PEX=-0.12,HDX=0.30,NKX=0.10,HDZ=0.12,RHP=0.45,LHP=-0.30,RKN=0.55,LKN=0.55,JAW=0.25,LAX=-0.90,LEL=-1.20,LAZ=-0.15,TRM=0.04,CRK=0.4");
    private static final double[] PULL = p("A0=-1.95,A1=0,A2=-1.25,A3=0,D0=0,D1=-0.85,D2=-0.52,CHX=-0.58,WAX=-0.22,PEX=-0.16,HDX=0.22,NKX=0.08,HDZ=0.10,RHP=0.50,LHP=-0.30,RKN=0.72,LKN=0.72,JAW=0.35,LAX=-1.00,LEL=-1.30,LAZ=-0.15,TRM=0.03,CRK=1.0");
    private static final double[] RECOVER = p("A0=-0.85,A1=0,A2=-0.45,A3=0,D0=0,D1=-0.18,D2=-0.98,CHX=-0.12,WAX=-0.04,PEX=-0.04,HDX=0.20,HDZ=0.14,RHP=0.40,LHP=-0.25,RKN=0.45,LKN=0.45,JAW=0.20,LAX=-0.95,LEL=-1.25,LAZ=-0.15,TRM=0.03,CRK=1.0");
    private static final double[] MISS_PULL = p("A0=-1.55,A1=0,A2=-1.00,A3=0,D0=0,D1=-0.70,D2=-0.70,CHX=-0.22,WAX=-0.08,HDX=0.05,RKN=0.18,LKN=0.18,LAX=-0.7,LEL=-1.0,LAZ=-0.1,CRK=0.8");
    private static final double[] FLICK = p("A0=-1.75,A1=0.05,A2=-0.70,A3=0.05,D0=0.02,D1=-0.72,D2=-0.69,CHX=-0.20,WAX=-0.06,HDX=-0.18,HDZ=0.30,JAW=0.30,RKN=0.10,LKN=0.10,LAX=0.2,LAZ=-0.3");
    private static final double[] SLACK = p("A0=-0.55,A1=0,A2=-0.95,A3=0.05,D0=0.10,D1=-0.45,D2=-0.88,CHX=0.06,HDX=0.15,HDZ=0.30,JAW=0.10");

    private static double sm(double x) { x = x < 0 ? 0 : Math.min(x, 1); return x * x * (3 - 2 * x); }

    private static double ramp(double t, double a, double b) { return sm((t - a) / (b - a)); }

    private static double[] mix(double[] a, double[] b, double f) {
        double[] r = new double[N];
        for (int i = 0; i < N; i++) r[i] = a[i] + (b[i] - a[i]) * f;
        return r;
    }

    /** Stroke weight of a reel cycle at cycle time u (0 = rod forward, 1 = rod pulled to him): a firm pull, a short hold, a quicker recovery. */
    public static double stroke(double u) { return u < 8 ? sm(u / 8.0) : (u < 10 ? 1.0 : 1.0 - ramp(u, 10, REEL_CYCLE)); }

    /** The pose channels of {@code phase} at {@code t} ticks into it. */
    static double[] sample(int phase, double t, double age) {
        switch (phase) {
            case CAST: {
                double[] a = mix(CARRY, RAISE, ramp(t, 0, 7));
                a = mix(a, RAISE_FAR, ramp(t, 7, 13));                     // the raise keeps creeping, shivering
                a = mix(a, WHIP, ramp(t, 10.5, CAST_RELEASE + 0.5));       // the sudden whip
                double[] follow = mix(WHIP, WAIT_P, ramp(t, CAST_RELEASE + 3, CAST_TICKS));
                return mix(a, follow, ramp(t, CAST_RELEASE + 0.5, CAST_RELEASE + 3));
            }
            case WAIT:
                return WAIT_P.clone();
            case HOOKED: {
                double[] a = mix(WAIT_P, BRACE, ramp(t, 0, 6));            // the line goes taut: he is dragged, throws his weight back and braces
                a[CHX] += -0.10 * Math.sin(Math.min(t, 6) * 0.5) * (1.0 - ramp(t, 6, 10));
                return a;
            }
            case REEL: {
                double u = t % REEL_CYCLE;
                double[] cyc = mix(RECOVER, PULL, stroke(u));
                return mix(BRACE, cyc, ramp(t, 0, 7));
            }
            case MISS: {
                double u = t % MISS_CYCLE;
                double w = u < 6 ? sm(u / 6.0) : 1.0 - ramp(u, 6, MISS_CYCLE);
                double[] a = mix(WAIT_P, MISS_PULL, w);
                a[HDY] += 0.35 * Math.sin(t * 0.9) * ramp(t, 4, 8);        // a disappointed shake of the head
                return mix(a, CARRY, ramp(t, MISS_TICKS - 5, MISS_TICKS));
            }
            case RELEASE: {
                double[] a = mix(FLICK, SLACK, ramp(t, 3, 9));
                a = mix(a, CARRY, ramp(t, 9, RELEASE_TICKS));
                return mix(mix(PULL, FLICK, 0.4), a, ramp(t, 0, 2.5));
            }
            default:
                return CARRY.clone();
        }
    }

    /** The blended channels for the entity's current rod state ({@link In#rodPhase}, {@link In#rodT}, previous phase while it fades out). */
    static double[] channels(In in) {
        double[] cur = sample(in.rodPhase, in.rodT, in.age);
        if (in.rodPrevPhase != 0 && in.rodBlend < 1.0F) {
            double[] prev = sample(in.rodPrevPhase, in.rodPrevT, in.age);
            cur = mix(prev, cur, sm(in.rodBlend));
        }
        return cur;
    }

    /** Right arm {pitch, yaw, elbow, roll} for the spear-arm code. */
    public static double[] arm(In in) {
        double[] c = channels(in);
        return new double[]{c[A0], c[A1], c[A2], c[A3]};
    }

    /** Unit direction of the rod tip, with a faint tremor while the line is under load. */
    public static double[] dir(In in) {
        double[] c = channels(in);
        double x = c[D0] + c[TRM] * Math.sin(in.age * 2.3), y = c[D1] + c[TRM] * 0.6 * Math.sin(in.age * 3.1 + 1.0), z = c[D2];
        double l = Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-9) return new double[]{0, -1, 0};
        return new double[]{x / l, y / l, z / l};
    }

    private static void legs(Out o, double rHip, double rKnee, double lHip, double lKnee) {
        o.rHipX += (float) rHip;
        o.rKneeX += (float) rKnee;
        o.lHipX += (float) lHip;
        o.lKneeX += (float) lKnee;
        o.rAnkleX -= (float) ((rHip + rKnee) * 0.85);
        o.lAnkleX -= (float) ((lHip + lKnee) * 0.85);
    }

    /** Body deltas (spine, head, braced legs, the left hand on the reel); called after the base pose, before the arm is solved. */
    static void applyBody(In in, Out o) {
        double[] c = channels(in);
        o.chestX += (float) c[CHX];
        o.waistX += (float) c[WAX];
        o.pelX += (float) c[PEX];
        o.neckAX += (float) c[NKX];
        o.headX += (float) c[HDX];
        o.headY += (float) c[HDY];
        o.headZ += (float) c[HDZ];
        o.chestZ += (float) c[CHZ];
        o.pelZ += (float) c[PEZ];
        o.waistY += (float) c[WAY];
        o.jawX += (float) c[JAW];
        legs(o, c[RHP], c[RKN], c[LHP], c[LKN]);
        o.lArmX += (float) c[LAX];
        o.lArmZ += (float) c[LAZ];
        o.lElbowX += (float) c[LEL];
        if (c[CRK] > 0.001) {
            // the left hand turns the reel
            double ang = in.age * 0.95;
            o.lWristX += (float) (c[CRK] * 0.45 * Math.sin(ang));
            o.lWristZ += (float) (c[CRK] * 0.35 * Math.cos(ang));
            o.lArmX += (float) (c[CRK] * 0.05 * Math.cos(ang));
        }
        if (c[TRM] > 0.0) {
            o.headZ += (float) (c[TRM] * 1.2 * Math.sin(in.age * 2.7 + 0.5));
            o.chestZ += (float) (c[TRM] * 0.6 * Math.sin(in.age * 2.1));
        }
        // the shaking of the whole body while he fights the line
        double w = shakeWeight(in.rodPhase, in.rodT);
        if (in.rodPrevPhase != 0 && in.rodBlend < 1.0F) {
            double b = sm(in.rodBlend);
            w = shakeWeight(in.rodPrevPhase, in.rodPrevT) * (1.0 - b) + w * b;      // the shaking fades with the phase blend
        }
        if (w > 0.0) {
            o.pelZ += (float) (0.025 * w * Math.sin(in.age * 1.9));
            o.waistY += (float) (0.03 * w * Math.sin(in.age * 1.3 + 1.0));
        }
        if (o.rootY != o.rootY) o.rootY = 0.0F;
    }

    private static double shakeWeight(int phase, double t) {
        return phase == REEL ? 1.0 : phase == HOOKED ? ramp(t, 0, 6) : 0.0;
    }

    /** Which reel stroke (0, 1, 2...) is running at {@code t} ticks into the REEL phase; the server plays a reel sound as each begins. */
    public static int strokeIndex(int t) { return Math.max(0, t) / REEL_CYCLE; }
}
