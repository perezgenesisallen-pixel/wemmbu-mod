package com.wemmbudweller.entity.ability;

import com.wemmbudweller.entity.ability.DwellerRig.Node;

/**
 * Geometry of the Berserker's screaming mouth (pure maths, no Minecraft classes), shared by the pose code and the face renderer.
 *
 * While he screams the lower jaw drops, narrows and tilts, and a long dark mouth is painted on the face plane, reaching from just under
 * the eyes down past the chin toward the collarbone (the tall, narrow mouth of SCP-096). All lengths are model pixels in
 * head-local space (+y down, forward = -z, the chin is y = 0, the chest's top edge is about y = +6).
 *
 * Because the head can pitch and shake a lot, the full stretch does not always fit in front of the chest. {@link #reach} walks the
 * neck chain and returns, separately for the painted mouth and for the jaw, the biggest fraction of the full stretch that stays clear of
 * the torso and the shoulder plates, so neither ever clips into the body. {@link #headHits} / {@link #limitHead} do the same for the head itself.
 */
public final class BerserkFace {
    private BerserkFace() {}

    /** The jaw bone's rest pivot (same numbers as the model layer definition): hinged at the back of the head. */
    public static final float JAW_PIVOT_Y = -1.0F, JAW_PIVOT_Z = 3.0F;
    /** The jaw box in jaw-local px: x -3..3, y 0..3, z -6..0. */
    private static final float JAW_X = 3.0F, JAW_H = 3.0F, JAW_D = 6.0F;
    /** At full stretch the jaw hangs this far below its rest position and tilts open by this much (radians). */
    public static final float JAW_DROP_MAX = 2.8F, JAW_TILT_MAX = 0.16F;
    /** While it drops the jaw also narrows by this fraction, so its corners stay out of the shoulder plates. */
    public static final float JAW_NARROW = 0.45F;
    /** The painted mouth: top edge (just under the eyes), shortest and longest length from there, half widths, and the plane it is painted on. */
    public static final float MOUTH_TOP = -4.0F, MOUTH_MIN_LEN = 1.2F, MOUTH_MAX_LEN = 9.4F, HALF_MIN = 1.1F, HALF_MAX = 2.15F;
    public static final float FACE_Z = -4.15F;

    /** Margin kept between the mouth and the body (px). */
    private static final double MARGIN = 0.15;

    /** stretch fraction 0..1 -> length of the painted mouth */
    public static float mouthLength(float s) { return MOUTH_MIN_LEN + (MOUTH_MAX_LEN - MOUTH_MIN_LEN) * s; }

    public static float halfWidth(float s) { return HALF_MIN + (HALF_MAX - HALF_MIN) * s; }

    public static float jawDrop(float s) { return JAW_DROP_MAX * s; }

    public static float jawTilt(float s) { return JAW_TILT_MAX * s; }

    /** x scale of the jaw box at stretch {@code s} */
    public static float jawWidth(float s) { return 1.0F - JAW_NARROW * s; }

    /** The head's transform relative to the chest for the neck/head angles in {@code o} (only the neck chain matters, the chest never moves relative to itself). */
    static Node headNode(DwellerMotion.Out o) {
        Node chest = Node.root(0.0);
        Node a = chest.child(DwellerRig.NECK_A, o.neckAX, o.neckAY, o.neckAZ);
        Node b = a.child(DwellerRig.NECK_B, o.neckBX, o.neckBY, o.neckBZ);
        return b.child(DwellerRig.HEAD, o.headX, o.headY, o.headZ);
    }

    /**
     * Fills {@code o.mouthReach} (painted mouth) and {@code o.jawReach} (dropped jaw): the biggest stretch fraction (0..1) that keeps each of them
     * out of the chest for the neck/head pose in {@code o}.
     */
    public static void reach(DwellerMotion.Out o) {
        Node head = headNode(o);
        o.mouthReach = search(head, true);
        o.jawReach = search(head, false);
    }

    private static float search(Node head, boolean panel) {
        if (fits(head, 1.0F, panel)) return 1.0F;
        if (!fits(head, 0.0F, panel)) return 0.0F;
        float lo = 0.0F, hi = 1.0F;
        for (int i = 0; i < 7; i++) {
            float mid = 0.5F * (lo + hi);
            if (fits(head, mid, panel)) lo = mid; else hi = mid;
        }
        return lo;
    }

    /** True when the painted mouth (panel) or the jaw box, at stretch {@code s}, does not touch the chest (checked on a dense sample of its faces). */
    static boolean fits(Node head, float s, boolean panel) {
        if (panel) {
            // a flat panel on the face plane
            double halfW = halfWidth(s), top = MOUTH_TOP, bottom = MOUTH_TOP + mouthLength(s);
            int ny = Math.max(2, (int) Math.ceil((bottom - top) / 0.5));
            for (int i = 0; i <= ny; i++) {
                double y = top + (bottom - top) * i / ny;
                for (int j = 0; j <= 4; j++) {
                    if (hits(head.point(-halfW + halfW * j / 2.0, y, FACE_Z))) return false;
                }
            }
            return true;
        }
        double drop = jawDrop(s), tilt = jawTilt(s), jx = JAW_X * jawWidth(s);
        double cs = Math.cos(tilt), sn = Math.sin(tilt);
        double py = JAW_PIVOT_Y + drop, pz = JAW_PIVOT_Z;
        for (int ix = 0; ix <= 4; ix++) {
            double x = -jx + jx * ix / 2.0;
            for (int iy = 0; iy <= 3; iy++) {
                double ly = JAW_H * iy / 3.0;
                for (int iz = 0; iz <= 6; iz++) {
                    double lz = -JAW_D + JAW_D * iz / 6.0;
                    // rotation about the hinge (x axis), the same convention as the vanilla model part
                    double y = py + ly * cs - lz * sn, z = pz + ly * sn + lz * cs;
                    if (hits(head.point(x, y, z))) return false;
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------ the head against the chest
    /** True when any sampled point of the head (box, crown layer, swollen cheek, skull lump) is inside the chest, the shoulder plates or the upper back. */
    public static boolean headHits(DwellerMotion.Out o) {
        return headHits(headNode(o));
    }

    private static final double[][] HEAD_POINTS = headSamples();

    private static double[][] headSamples() {
        java.util.List<double[]> l = new java.util.ArrayList<>();
        // the head box with its 0.5 px crown layer: a grid over the whole shell, x -4.5..4.5, y -9.5..0.5, z -4.5..4.5 (about 1.8 px apart)
        int n = 5;
        for (int ix = 0; ix <= n; ix++)
            for (int iy = 0; iy <= n; iy++)
                for (int iz = 0; iz <= n; iz++) {
                    boolean edge = ix == 0 || ix == n || iy == 0 || iy == n || iz == 0 || iz == n;
                    if (edge) l.add(new double[]{-4.5 + 9.0 * ix / n, -9.5 + 10.0 * iy / n, -4.5 + 9.0 * iz / n});
                }
        // the swollen left cheek (x 4..5, y -5..-2, z -2..1) and the lump at the back of the skull (x -3..0, y -8..-5, z 4..5)
        for (double y : new double[]{-5, -3.5, -2}) for (double z : new double[]{-2, -0.5, 1}) l.add(new double[]{5.0, y, z});
        for (double x : new double[]{-3, -1.5, 0}) for (double y : new double[]{-8, -6.5, -5}) l.add(new double[]{x, y, 5.0});
        return l.toArray(new double[0][]);
    }

    private static boolean headHits(Node head) {
        for (double[] q : HEAD_POINTS) if (hitsBody(head.point(q[0], q[1], q[2]))) return true;
        return false;
    }

    /**
     * The head never sinks into the chest, the shoulders or the upper back: when a pose (or the head shake) would put it there, the bend of the
     * neck chain (pitch and roll; the turn stays) is eased toward the neutral pose by the smallest amount that clears. Does nothing when there is no contact.
     */
    public static void limitHead(DwellerMotion.Out o) {
        if (!headHits(headNode(o))) return;
        float ax = o.neckAX, bx = o.neckBX, hx = o.headX, az = o.neckAZ, bz = o.neckBZ, hz = o.headZ;
        float lo = 0.0F, hi = 1.0F;
        for (int i = 0; i < 8; i++) {
            float k = 0.5F * (lo + hi);
            o.neckAX = ax * k; o.neckBX = bx * k; o.headX = hx * k; o.neckAZ = az * k; o.neckBZ = bz * k; o.headZ = hz * k;
            if (headHits(headNode(o))) hi = k; else lo = k;
        }
        o.neckAX = ax * lo; o.neckBX = bx * lo; o.headX = hx * lo; o.neckAZ = az * lo; o.neckBZ = bz * lo; o.headZ = hz * lo;
    }

    /** A point (chest-local px) inside the torso, a shoulder plate or the protruding upper back. */
    static boolean hitsBody(double[] p) {
        if (hits(p)) return true;
        double x = p[0], y = p[1], z = p[2], m = MARGIN;
        if (x > -2 - m && x < 2 + m && y > -8 - m && y < -4 + m && z > 1.5 - m && z < 3.5 + m) return true;     // upper back
        return x > 0 - m && x < 1 + m && y > -8.5 - m && y < -6.5 + m && z > 3.5 - m && z < 4.5 + m;            // spine knot
    }

    /** A point (chest-local px) inside the torso or one of the shoulder plates (with a safety margin). */
    static boolean hits(double[] p) {
        double x = p[0], y = p[1], z = p[2], m = MARGIN;
        if (x > -3 - m && x < 3 + m && y > -9 - m && y < 0 + m && z > -1.5 - m && z < 1.5 + m) return true;     // torso
        if (x > -6 - m && x < -2 + m && y > -9 - m && y < -7 + m && z > -2 - m && z < 2 + m) return true;       // low right plate
        return x > 1 - m && x < 6 + m && y > -10 - m && y < -8 + m && z > -2 - m && z < 2 + m;                // higher left plate
    }
}
