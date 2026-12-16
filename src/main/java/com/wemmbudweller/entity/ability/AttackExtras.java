package com.wemmbudweller.entity.ability;

import com.wemmbudweller.entity.ability.DwellerMotion.In;
import com.wemmbudweller.entity.ability.DwellerMotion.Out;
import com.wemmbudweller.entity.ability.DwellerRig.Node;

/**
 * Extra body channels of the v1.8 attack variants, applied on top of the {@link FlailPose} keys (pure maths, shared by the client model and
 * the server's flail-position helper, so the visible flail and the hit effects agree). The pose keys drive the weapon arm, the lean and the
 * torso twist; these channels add what the keys cannot express: sideways roll of the spine (the crooked swing), the knees giving way, the
 * legs of the lunge, the left arm, a quiver, and the two-handed grip (the left arm is solved onto the handle).
 * Bones used: pelvis, waist, chest, neck_a, head, jaw, left/right arm and forearm, left/right leg, shin (the model's real part names).
 */
public final class AttackExtras {
    private AttackExtras() {}

    // channels
    static final int PELZ = 0, WAISTZ = 1, CHESTZ = 2, NECKZ = 3, HEADZ = 4, HEADY = 5, LEGW = 6, RHIP = 7, LHIP = 8, RKNEE = 9, LKNEE = 10,
            LARMX = 11, LARMZ = 12, LELB = 13, GRIP = 14, JAW = 15, RARMZ = 16, HEADX = 17, CHESTX = 18, PELX = 19, TREMOR = 20, N = 21;
    private static final String[] NAMES = {"PELZ", "WAISTZ", "CHESTZ", "NECKZ", "HEADZ", "HEADY", "LEGW", "RHIP", "LHIP", "RKNEE", "LKNEE",
            "LARMX", "LARMZ", "LELB", "GRIP", "JAW", "RARMZ", "HEADX", "CHESTX", "PELX", "TREMOR"};

    private static final int SMOOTH = 0, ACCEL = 1, LINEAR = 2;

    private record Key(float t, int ease, float[] v) {}

    private static final Key[][] KEYS = new Key[AttackType.values().length][];

    private static Key k(float t, int ease, String spec) {
        float[] v = new float[N];
        if (!spec.isEmpty()) {
            for (String part : spec.split(",")) {
                String[] kv = part.trim().split("=");
                int ch = -1;
                for (int i = 0; i < N; i++) if (NAMES[i].equals(kv[0])) ch = i;
                if (ch < 0) throw new IllegalArgumentException("unknown channel " + kv[0]);
                v[ch] = Float.parseFloat(kv[1]);
            }
        }
        return new Key(t, ease, v);
    }

    static {
        KEYS[AttackType.OVERHEAD_WHIRL.ordinal()] = new Key[]{
                k(0, LINEAR, ""),
                k(6, SMOOTH, "CHESTZ=0.10,HEADZ=0.12,RKNEE=0.10,LKNEE=0.10"),
                k(12, SMOOTH, "CHESTZ=-0.14,HEADZ=-0.10,HEADY=0.35,RKNEE=0.15,LKNEE=0.15,LARMZ=-0.3"),
                k(18, SMOOTH, "CHESTZ=0.12,HEADY=-0.30,RKNEE=0.15,LKNEE=0.15,LARMZ=-0.2"),
                k(22, ACCEL, "RKNEE=0.25,LKNEE=0.20,LARMX=0.4"),
                k(28, LINEAR, "RKNEE=0.2,LKNEE=0.15,LARMX=0.3"),
                k(40, SMOOTH, "")};

        KEYS[AttackType.REAPER_SWEEP.ordinal()] = new Key[]{
                k(0, LINEAR, ""),
                k(8, SMOOTH, "PELZ=0.10,CHESTZ=-0.12,RKNEE=0.20,LKNEE=0.25,HEADY=-0.35,LARMZ=-0.2"),
                k(12, LINEAR, "PELZ=0.10,CHESTZ=-0.12,RKNEE=0.20,LKNEE=0.25,HEADY=-0.35,LARMZ=-0.2"),
                k(16, ACCEL, "PELZ=-0.12,CHESTZ=0.14,RKNEE=0.25,LKNEE=0.20,HEADY=0.35,LARMZ=-0.5"),
                k(25, LINEAR, "PELZ=-0.12,CHESTZ=0.14,RKNEE=0.25,LKNEE=0.20,HEADY=0.40,LARMZ=-0.5"),
                k(31, ACCEL, "PELZ=0.12,CHESTZ=-0.14,RKNEE=0.20,LKNEE=0.25,HEADY=-0.40,LARMZ=-0.2"),
                k(37, LINEAR, "PELZ=0.10,CHESTZ=-0.12,RKNEE=0.2,LKNEE=0.2,HEADY=-0.35"),
                k(50, SMOOTH, "")};

        KEYS[AttackType.HAMMER_DROP.ordinal()] = new Key[]{
                k(0, LINEAR, ""),
                k(12, SMOOTH, "LEGW=0.85,RHIP=0.05,LHIP=0.0,RKNEE=0.02,LKNEE=0.02,PELX=-0.10,CHESTX=-0.18,LARMX=-2.2,LARMZ=-0.2,LELB=-0.4,TREMOR=0.03"),
                k(26, LINEAR, "LEGW=0.85,RHIP=0.05,LHIP=0.0,RKNEE=0.02,LKNEE=0.02,PELX=-0.10,CHESTX=-0.18,LARMX=-2.3,LARMZ=-0.2,LELB=-0.4,TREMOR=0.06"),
                k(36, ACCEL, "LEGW=0.6,RHIP=-0.5,LHIP=0.45,RKNEE=0.7,LKNEE=0.6,PELX=0.25,CHESTX=0.35,HEADX=0.3,LARMX=0.0,JAW=0.0"),
                k(46, LINEAR, "LEGW=0.6,RHIP=-0.5,LHIP=0.45,RKNEE=0.7,LKNEE=0.6,PELX=0.25,CHESTX=0.35,HEADX=0.3"),
                k(60, SMOOTH, "")};

        KEYS[AttackType.CROOKED_SWING.ordinal()] = new Key[]{
                k(0, LINEAR, ""),
                k(9, SMOOTH, "PELZ=0.35,CHESTZ=-0.55,WAISTZ=0.30,NECKZ=0.25,HEADZ=0.45,RKNEE=0.10,LKNEE=0.50,LHIP=0.20"),
                k(14, SMOOTH, "PELZ=0.35,CHESTZ=-0.55,WAISTZ=0.30,NECKZ=0.25,HEADZ=0.45,RKNEE=0.10,LKNEE=0.50,LHIP=0.20"),
                k(20, ACCEL, "PELZ=-0.30,CHESTZ=0.50,WAISTZ=-0.25,NECKZ=-0.20,HEADZ=-0.50,RKNEE=0.55,LKNEE=0.10"),
                k(26, LINEAR, "PELZ=-0.30,CHESTZ=0.50,WAISTZ=-0.25,NECKZ=-0.20,HEADZ=-0.50,RKNEE=0.55,LKNEE=0.10"),
                k(42, SMOOTH, "")};

        KEYS[AttackType.LUNGE_STAB.ordinal()] = new Key[]{
                k(0, LINEAR, ""),
                k(3, SMOOTH, "LEGW=1,RHIP=-0.5,LHIP=0.35,RKNEE=1.0,LKNEE=0.8"),
                k(8, ACCEL, "LEGW=1,RHIP=-1.2,LHIP=0.9,RKNEE=1.3,LKNEE=0.2,LARMX=0.5"),
                k(11, ACCEL, "LEGW=1,RHIP=-1.0,LHIP=0.8,RKNEE=0.35,LKNEE=0.25,PELX=0.15,LARMX=0.9"),
                k(17, LINEAR, "LEGW=0.8,RHIP=-0.8,LHIP=0.6,RKNEE=0.5,LKNEE=0.3,LARMX=0.6"),
                k(30, SMOOTH, "")};

        KEYS[AttackType.TWO_HAND_SMASH.ordinal()] = new Key[]{
                k(0, LINEAR, ""),
                k(6, SMOOTH, "GRIP=1"),
                k(10, SMOOTH, "GRIP=1,RKNEE=0.10,LKNEE=0.10"),
                k(22, SMOOTH, "GRIP=1,RKNEE=0.15,LKNEE=0.15,CHESTX=-0.1"),
                k(31, ACCEL, "GRIP=1,RKNEE=0.55,LKNEE=0.50,PELX=0.1"),
                k(44, LINEAR, "GRIP=1,RKNEE=0.45,LKNEE=0.40"),
                k(52, SMOOTH, "GRIP=0"),
                k(58, SMOOTH, "")};

        KEYS[AttackType.DELAYED_WINDUP.ordinal()] = new Key[]{
                k(0, LINEAR, ""),
                k(14, SMOOTH, "HEADZ=0.50,CHESTZ=0.15,TREMOR=0.0"),
                k(24, SMOOTH, "HEADZ=-0.60,HEADY=0.2,CHESTZ=0.05,TREMOR=0.04"),
                k(34, SMOOTH, "HEADZ=0.70,HEADY=0.4,LARMZ=-0.5,RARMZ=0.3,NECKZ=0.2,TREMOR=0.07"),
                k(45, SMOOTH, "HEADZ=-0.90,HEADY=-0.5,CHESTZ=-0.20,NECKZ=0.3,LARMZ=-0.5,RARMZ=0.3,TREMOR=0.12"),
                k(47, ACCEL, "RKNEE=0.4,LKNEE=0.3,PELX=0.1"),
                k(53, LINEAR, "RKNEE=0.3,LKNEE=0.2"),
                k(68, SMOOTH, "")};

        KEYS[AttackType.SNAP_STRIKE.ordinal()] = new Key[]{
                k(0, LINEAR, ""),
                k(3, SMOOTH, "HEADZ=0.15"),
                k(6, ACCEL, "HEADX=0.15,HEADY=-0.2,RKNEE=0.2,LKNEE=0.2,CHESTZ=-0.05"),
                k(10, LINEAR, "HEADX=0.1,RKNEE=0.15,LKNEE=0.15"),
                k(22, SMOOTH, "")};
    }

    private static float sm(float x) { x = x < 0 ? 0 : Math.min(x, 1); return x * x * (3 - 2 * x); }

    /** The channel values of {@code type} at attack time t (held after the last key). */
    static float[] sample(AttackType type, float t) {
        Key[] keys = KEYS[type.ordinal()];
        float[] r = new float[N];
        if (keys == null || t < 0) return r;
        if (t >= keys[keys.length - 1].t) return keys[keys.length - 1].v.clone();
        for (int i = 1; i < keys.length; i++) {
            if (t < keys[i].t) {
                Key a = keys[i - 1], b = keys[i];
                float f = (t - a.t) / (b.t - a.t);
                f = switch (b.ease) {
                    case ACCEL -> f * f * f;
                    case LINEAR -> f;
                    default -> sm(f);
                };
                for (int c = 0; c < N; c++) r[c] = a.v[c] + (b.v[c] - a.v[c]) * f;
                return r;
            }
        }
        return r;
    }

    /** Adds the extra channels of an attack variant at time {@code atk} (called at the end of the body pose). */
    static void apply(In in, float atk, AttackType type, Out o) {
        float[] c = sample(type, atk);
        if (in.missed && atk >= type.missStart()) {
            float keep = 1.0F - sm((atk - type.missStart()) / 6.0F);    // the stumble takes over after a miss
            for (int i = 0; i < N; i++) c[i] *= keep;
        }
        float leg = 1.0F - c[LEGW];
        o.rHipX = o.rHipX * leg + c[RHIP];
        o.lHipX = o.lHipX * leg + c[LHIP];
        o.rKneeX = o.rKneeX * leg + c[RKNEE];
        o.lKneeX = o.lKneeX * leg + c[LKNEE];
        if (c[LEGW] > 0.001F) {
            o.rAnkleX = -(o.rHipX + o.rKneeX) * 0.85F + 0.1F;
            o.lAnkleX = -(o.lHipX + o.lKneeX) * 0.85F + 0.1F;
        } else {
            o.rAnkleX -= (c[RHIP] + c[RKNEE]) * 0.85F;
            o.lAnkleX -= (c[LHIP] + c[LKNEE]) * 0.85F;
        }
        o.pelZ += c[PELZ];
        o.waistZ += c[WAISTZ];
        o.chestZ += c[CHESTZ];
        o.neckAZ += c[NECKZ];
        o.headZ += c[HEADZ];
        o.headY += c[HEADY];
        o.headX += c[HEADX];
        o.chestX += c[CHESTX];
        o.pelX += c[PELX];
        o.jawX += c[JAW];
        o.rArmZ += c[RARMZ];
        o.lArmX += c[LARMX];
        o.lArmZ += c[LARMZ];
        o.lElbowX += c[LELB];
        if (c[TREMOR] > 0.0F) {
            // a quiver on the weapon arm and the head
            float q = c[TREMOR];
            o.rArmX += q * (float) Math.sin(atk * 2.3F);
            o.rArmZ += q * 0.6F * (float) Math.sin(atk * 1.9F + 1.0F);
            o.headZ += q * 0.8F * (float) Math.sin(atk * 2.7F + 0.5F);
            o.headY += q * 0.5F * (float) Math.sin(atk * 3.1F);
        }
        if (c[GRIP] > 0.001F) gripLeft(o, c[GRIP]);
    }

    // ------------------------------------------------------------------ two-handed grip: the left arm is solved onto the handle
    private static final double[] LO = {-3.5, -1.5, -1.4, -2.4}, HI = {1.0, 1.5, 0.8, 0.0};

    /** Left palm centre (model px) for the shoulder pitch / yaw / roll and the elbow angle {x, y, z, elbow}. */
    private static double[] palm(Node chest, double[] q, Out o) {
        Node arm = chest.child(DwellerRig.L_ARM, q[0], q[1], q[2]);
        Node fore = arm.child(DwellerRig.ELBOW, q[3], 0, 0);
        Node wrist = fore.child(DwellerRig.WRIST, 0.3, 0, 0);
        Node hand = wrist.child(new double[]{0, 0, 0}, 0, 0.0, 0);
        return hand.point(0, 1.5, 0);
    }

    /** Where the left hand takes hold of the handle (model px): the point of the first handle segment nearest to the left shoulder. */
    static double[] handlePoint(Out o) {
        Node root = Node.root(0.0);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        Node rArm = chest.child(DwellerRig.R_ARM, o.rArmX, o.rArmY, o.rArmZ);
        Node rFore = rArm.child(DwellerRig.ELBOW, o.rElbowX, 0, 0);
        Node rWrist = rFore.child(DwellerRig.WRIST, o.rWristX, 0, o.rWristZ);
        Node rHand = rWrist.child(new double[]{0, 0, 0}, 0, o.rHandY, 0);
        Node weapon = rHand.child(DwellerRig.WEAPON_HAND, 0, 0, -Math.PI / 2.0);
        double[] sh = chest.child(DwellerRig.L_ARM, 0, 0, 0).p;
        double[] axis = DwellerRig.apply(weapon.r, 0, 1, 0);
        double d = (sh[0] - weapon.p[0]) * axis[0] + (sh[1] - weapon.p[1]) * axis[1] + (sh[2] - weapon.p[2]) * axis[2];
        double y = Math.max(4.0, Math.min(9.0, d));
        return weapon.point(0, y, 0);
    }

    /** Distance (px) between the left palm and the handle for the arm angles currently in {@code o}; used by the offline checks. */
    public static double gripError(Out o) {
        Node root = Node.root(0.0);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        double[] p = palm(chest, new double[]{o.lArmX, o.lArmY, o.lArmZ, o.lElbowX}, o);
        double[] t = handlePoint(o);
        return Math.sqrt((p[0] - t[0]) * (p[0] - t[0]) + (p[1] - t[1]) * (p[1] - t[1]) + (p[2] - t[2]) * (p[2] - t[2]));
    }

    private static void gripLeft(Out o, float w) {
        Node root = Node.root(0.0);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        double[] tg = handlePoint(o);
        // several starting guesses (the first mirrors the weapon arm so the solution follows it smoothly); the first one that reaches the handle wins
        double[][] seeds = {{o.rArmX * 0.9, 0.3, -0.3, Math.max(-1.2, Math.min(-0.1, o.rElbowX * 0.6))}, {-1.1, 0.0, -0.3, -0.9}, {-2.4, 0.4, -0.2, -0.2}, {-1.6, 0.8, -0.3, -0.1}, {-2.9, 0.0, -0.1, -0.1}};
        double[] q = null;
        double bestErr = 1e9;
        for (double[] seed : seeds) {
            double[] c = solve(chest, tg, seed, o);
            double[] p = palm(chest, c, o);
            double e = Math.sqrt((p[0] - tg[0]) * (p[0] - tg[0]) + (p[1] - tg[1]) * (p[1] - tg[1]) + (p[2] - tg[2]) * (p[2] - tg[2]));
            if (e < bestErr - 1e-9) { bestErr = e; q = c; }
            if (e < 6.0) break;      // good enough: keep the smooth, arm-following solution (later seeds only rescue a failed reach)
        }
        o.lArmX = lerp(w, o.lArmX, (float) q[0]);
        o.lArmY = lerp(w, o.lArmY, (float) q[1]);
        o.lArmZ = lerp(w, o.lArmZ, (float) q[2]);
        o.lElbowX = lerp(w, o.lElbowX, (float) q[3]);
        o.lWristX = lerp(w, o.lWristX, 0.3F);
        o.lWristZ = lerp(w, o.lWristZ, 0.0F);
        o.lHandY = lerp(w, o.lHandY, 0.0F);
        for (int i = 0; i < 4; i++) {
            o.lFingA[i] = lerp(w, o.lFingA[i], -1.25F);
            o.lFingB[i] = lerp(w, o.lFingB[i], -1.35F);
        }
        o.lThumbA = lerp(w, o.lThumbA, -1.3F);
        o.lThumbB = lerp(w, o.lThumbB, -0.5F);
    }

    private static double[] solve(Node chest, double[] tg, double[] start, Out o) {
        double[] q = start.clone();
        for (int j = 0; j < 4; j++) q[j] = Math.max(LO[j], Math.min(HI[j], q[j]));
        for (int it = 0; it < 40; it++) {
            double[] p0 = palm(chest, q, o);
            double[] e = {tg[0] - p0[0], tg[1] - p0[1], tg[2] - p0[2]};
            if (e[0] * e[0] + e[1] * e[1] + e[2] * e[2] < 0.01) break;
            double[][] J = new double[3][4];
            for (int j = 0; j < 4; j++) {
                double[] q2 = q.clone();
                q2[j] += 1.0E-3;
                double[] p1 = palm(chest, q2, o);
                for (int i = 0; i < 3; i++) J[i][j] = (p1[i] - p0[i]) / 1.0E-3;
            }
            double[][] A = new double[3][3];
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
                double s = i == j ? 1.0 : 0.0;
                for (int m = 0; m < 4; m++) s += J[i][m] * J[j][m];
                A[i][j] = s;
            }
            double[] y = solve3(A, e);
            for (int j = 0; j < 4; j++) {
                double d = 0;
                for (int i = 0; i < 3; i++) d += J[i][j] * y[i];
                d = Math.max(-0.35, Math.min(0.35, d));
                q[j] = Math.max(LO[j], Math.min(HI[j], q[j] + d));
            }
        }
        return q;
    }

    private static float lerp(float f, float a, float b) { return a + f * (b - a); }

    private static double[] solve3(double[][] a, double[] b) {
        double det = a[0][0] * (a[1][1] * a[2][2] - a[1][2] * a[2][1]) - a[0][1] * (a[1][0] * a[2][2] - a[1][2] * a[2][0]) + a[0][2] * (a[1][0] * a[2][1] - a[1][1] * a[2][0]);
        double[] r = new double[3];
        for (int c = 0; c < 3; c++) {
            double[][] m = {a[0].clone(), a[1].clone(), a[2].clone()};
            for (int i = 0; i < 3; i++) m[i][c] = b[i];
            double d = m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]);
            r[c] = d / det;
        }
        return r;
    }
}
