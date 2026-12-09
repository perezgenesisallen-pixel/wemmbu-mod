package com.wemmbudweller.entity.ability;

/**
 * Pure-math skeleton of the Wemmbu Dweller (no Minecraft classes). All lengths are in model pixels
 * (16 px = 1 block) in the same space as the model layer definition: +x is the entity's left, +y is
 * DOWN, forward is -z, and the ground is at y = 24. The client model builds its parts from the same
 * constants, and {@link DwellerMotion} uses this class for forward kinematics (foot-to-ground snapping,
 * flail chain physics, server-side flail position), so the visible flail and the damage position agree.
 */
public final class DwellerRig {
    private DwellerRig() {}

    public static final double GROUND = 24.0;

    // ---- joint offsets (relative to the parent joint)
    public static final double[] PELVIS = {0, -3, 0};
    public static final double[] WAIST = {0, -3, 0};
    public static final double[] CHEST = {0, -6, 0};
    public static final double[] NECK_A = {0, -9, 0.5};
    public static final double[] NECK_B = {0, -3, 0};
    public static final double[] HEAD = {0, -3, 0};
    public static final double[] R_ARM = {-4.6, -7.6, 0};
    public static final double[] L_ARM = {4.8, -6.6, 0};
    public static final double[] ELBOW = {0, 11, 0};
    public static final double[] WRIST = {0, 12, 0};
    public static final double[] R_HIP = {-2.4, -3, 0};
    public static final double[] L_HIP = {2.6, -3, 0};
    public static final double[] KNEE = {0, 12, 0};
    public static final double[] ANKLE = {0, 13, 0};
    /** The dedicated weapon bone, relative to the right hand: the handle runs through the curled fingers. */
    public static final double[] WEAPON_HAND = {-3, 2, -2.4};
    public static final double[] HANDLE_2 = {0, 10, 0};
    public static final double[] LINK_0 = {0, 6, 0};
    public static final double[] LINK_N = {0, 3.5, 0};
    public static final double[] BALL = {0, 3.5, 0};
    public static final double BALL_CENTER = 2.5, BALL_RADIUS = 3.5;
    public static final int LINKS = 5;
    /** finger geometry */
    public static final double PALM_BOTTOM = 3, FINGER_A = 4, FINGER_B = 3;
    public static final double[] FINGER_X = {-1.5, -0.5, 0.5, 1.5};

    // ---------------------------------------------------------------- tiny matrix helpers (row-major 3x3)
    public static double[] rot(double z, double y, double x) {
        double cz = Math.cos(z), sz = Math.sin(z), cy = Math.cos(y), sy = Math.sin(y), cx = Math.cos(x), sx = Math.sin(x);
        // Rz * Ry * Rx
        return new double[]{
                cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx,
                sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx,
                -sy, cy * sx, cy * cx};
    }

    public static double[] mul(double[] a, double[] b) {
        double[] r = new double[9];
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++)
                r[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j];
        return r;
    }

    public static double[] apply(double[] m, double x, double y, double z) {
        return new double[]{m[0] * x + m[1] * y + m[2] * z, m[3] * x + m[4] * y + m[5] * z, m[6] * x + m[7] * y + m[8] * z};
    }

    /** Multiplies by the transpose (= inverse for rotations). */
    public static double[] applyInv(double[] m, double x, double y, double z) {
        return new double[]{m[0] * x + m[3] * y + m[6] * z, m[1] * x + m[4] * y + m[7] * z, m[2] * x + m[5] * y + m[8] * z};
    }

    /** A joint: world position and orientation in model space. */
    public static final class Node {
        public final double[] p;
        public final double[] r;

        Node(double[] p, double[] r) { this.p = p; this.r = r; }

        public static Node root(double y) { return new Node(new double[]{0, y, 0}, new double[]{1, 0, 0, 0, 1, 0, 0, 0, 1}); }

        /** Child joint at {@code off} with the part's own rotation (same order as the vanilla ModelPart). */
        public Node child(double[] off, double rx, double ry, double rz) {
            double[] o = apply(r, off[0], off[1], off[2]);
            return new Node(new double[]{p[0] + o[0], p[1] + o[1], p[2] + o[2]}, mul(r, rot(rz, ry, rx)));
        }

        public double[] point(double x, double y, double z) {
            double[] o = apply(r, x, y, z);
            return new double[]{p[0] + o[0], p[1] + o[1], p[2] + o[2]};
        }
    }

    /** Model space (px) to a world offset relative to the entity's feet, in blocks, in the entity's own frame (left, up, forward). */
    public static double[] toEntityFrame(double[] m) {
        return new double[]{m[0] / 16.0, (GROUND - m[1]) / 16.0, -m[2] / 16.0};
    }
}
