package com.wemmbudweller.entity.ability;

/**
 * Pure maths: where the spear tip points, as a unit vector in model space (+x entity's left, +y DOWN, forward = -z),
 * for every moment of every spear move. {@link DwellerMotion} then bends the wrist so the shaft really runs through
 * the fist in that direction (the fingers curl around the shaft for any direction).
 */
public final class SpearPose {
    private SpearPose() {}

    private static double sm(double x) {
        x = x < 0 ? 0 : Math.min(x, 1);
        return x * x * (3 - 2 * x);
    }

    private static double ramp(double t, double a, double b) { return sm((t - a) / (b - a)); }

    private static double[] mix(double[] a, double[] b, double f) {
        return new double[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
    }

    private static double[] norm(double[] v) {
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (l < 1e-9) return new double[]{0, -1, 0};
        return new double[]{v[0] / l, v[1] / l, v[2] / l};
    }

    // key directions
    private static final double[] UP_BACK = {0.0, -0.95, 0.30};
    private static final double[] FWD = {-0.04, -0.10, -1.0};
    private static final double[] FWD_LOW = {-0.02, 0.10, -1.0};
    private static final double[] DOWN_FWD = {0.0, 0.62, -0.78};
    private static final double[] THROW_READY = {-0.05, -0.85, -0.53};
    private static final double[] RUN_CARRY = {0.10, -0.32, -0.94};

    /** Idle / carrying direction: tilted up and forward, a little sway, laid forward while running. */
    public static double[] carry(float age, float runAmount, boolean frenzy) { return carry(age, runAmount, frenzy, 0.0F); }

    /** Held low and forward while he is crouched or crawling so the tip never rises into the ceiling. */
    private static final double[] LOW_CARRY = {0.06, -0.20, -0.98};
    private static final double[] CRAWL_CARRY = {0.04, -0.02, -1.0};

    public static double[] carry(float age, float runAmount, boolean frenzy, float crouch) {
        double[] c = carryStanding(age, runAmount, frenzy);
        if (crouch <= 0.001F) return c;
        double[] low = crouch <= 1.0F ? LOW_CARRY : mix(LOW_CARRY, CRAWL_CARRY, Math.min(1.0, (crouch - 1.0) / 2.0));
        return norm(mix(c, low, sm(Math.min(1.0, crouch / 0.8))));
    }

    private static double[] carryStanding(float age, float runAmount, boolean frenzy) {
        double sway = Math.sin(age * 0.05) * 0.05 + (frenzy ? Math.sin(age * 0.9) * 0.03 : 0);
        double[] idle = {0.18 + sway, -0.80 + Math.sin(age * 0.037) * 0.03, -0.57 + Math.sin(age * 0.041 + 1.0) * 0.04};
        return norm(mix(norm(idle), RUN_CARRY, Math.min(1.0, Math.max(0.0, runAmount))));
    }

    /** Tip direction at attack tick t (-1 = not attacking). */
    public static double[] dir(SpearMove move, float t, float age, float runAmount, boolean frenzy) { return dir(move, t, age, runAmount, frenzy, 0.0F); }

    public static double[] dir(SpearMove move, float t, float age, float runAmount, boolean frenzy, float crouch) {
        double[] carry = carry(age, runAmount, frenzy, crouch);
        if (move == null || t < 0) return carry;
        double total = move.total();
        double imp = move.impact();
        double[] d;
        switch (move) {
            case DIAMOND_THRUST -> {
                d = mix(carry, FWD, ramp(t, 0, 9));
                d = mix(d, carry, ramp(t, imp + 3, total - 3));
            }
            case DIAMOND_DASH, SHADOW_DASH -> {
                d = mix(carry, FWD_LOW, ramp(t, 0, 5));
                d = mix(d, carry, ramp(t, imp + 4, total - 2));
            }
            case NETHERITE_IMPALE -> {
                d = mix(carry, UP_BACK, ramp(t, 0, imp - 8));
                d = mix(d, DOWN_FWD, ramp(t, imp - 8, imp));
                d = mix(d, carry, ramp(t, imp + 8, total - 3));
            }
            default -> {   // throws: shoulder the spear, then let it go
                d = mix(carry, THROW_READY, ramp(t, 0, 8));
                d = mix(d, FWD, ramp(t, imp - 4, imp));
                d = mix(d, carry, ramp(t, imp + 3, total - 3));
            }
        }
        return norm(d);
    }

    /** Spear lengths (model px) measured from the grip point along the shaft: butt end and tip. Must match tools/generate_spears.py. */
    public static final double BUTT_D = -12, TIP_D = 41, BUTT_N = -14, TIP_N = 48;

    public static double tip(int weapon) { return weapon == Weapon.ROD ? RodPose.TIP : weapon == Weapon.NETHERITE ? TIP_N : TIP_D; }

    public static double butt(int weapon) { return weapon == Weapon.ROD ? RodPose.BUTT : weapon == Weapon.NETHERITE ? BUTT_N : BUTT_D; }

    // arm keyframes: {shoulder pitch in body space, shoulder yaw, elbow, shoulder roll}
    public static final double[] A_CARRY = {-0.30, 0.0, -1.35, 0.09};
    private static final double[] A_COCK = {-0.65, 0.0, -1.30, 0.05};
    private static final double[] A_STAB = {-0.95, 0.0, -0.20, -0.10};
    private static final double[] A_DASH = {-0.70, 0.0, -0.30, -0.05};
    private static final double[] A_RAISE = {-2.55, 0.0, -0.45, 0.0};
    private static final double[] A_SLAM = {-0.50, 0.0, -0.15, -0.10};
    private static final double[] A_SHOULDER = {-2.00, 0.0, -0.45, 0.05};
    private static final double[] A_RELEASE = {-1.30, 0.0, -0.20, -0.10};
    /** hand empty: hanging loosely / reaching out to call the spear back */
    public static final double[] A_LOOSE = {-0.15, 0.0, -0.70, 0.09};
    public static final double[] A_REACH = {-1.25, 0.0, -0.35, -0.05};

    private static double[] mixA(double[] a, double[] b, double f) {
        return new double[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f, a[3] + (b[3] - a[3]) * f};
    }

    /** Right arm angles (see the keyframes above) at attack tick t; t < 0 = carrying the spear. */
    public static double[] arm(SpearMove move, float t, float age, boolean frenzy) { return arm(move, t, age, frenzy, null); }

    /** {@code crouchCarry}: the carry pose to start from while crouched (null = standing). */
    public static double[] arm(SpearMove move, float t, float age, boolean frenzy, double[] crouchCarry) {
        double[] carry = crouchCarry != null ? crouchCarry.clone() : A_CARRY.clone();
        carry[0] += Math.sin(age * 0.05) * 0.03 + (frenzy ? Math.sin(age * 0.8) * 0.02 : 0);
        if (move == null || t < 0) return carry;
        double total = move.total();
        double imp = move.impact();
        double[] a;
        switch (move) {
            case DIAMOND_THRUST -> {
                a = mixA(carry, A_COCK, ramp(t, 0, 7));
                a = mixA(a, A_STAB, ramp(t, 7, 11));
                a = mixA(a, carry, ramp(t, imp + 2, total - 3));
            }
            case DIAMOND_DASH, SHADOW_DASH -> {
                a = mixA(carry, A_DASH, ramp(t, 0, 5));
                a = mixA(a, carry, ramp(t, imp + 4, total - 2));
            }
            case NETHERITE_IMPALE -> {
                a = mixA(carry, A_RAISE, ramp(t, 0, imp - 8));
                a = mixA(a, A_SLAM, ramp(t, imp - 8, imp));
                a = mixA(a, carry, ramp(t, imp + 8, total - 3));
            }
            default -> {
                a = mixA(carry, A_SHOULDER, ramp(t, 0, 8));
                a = mixA(a, A_RELEASE, ramp(t, imp - 4, imp));
                a = mixA(a, carry, ramp(t, imp + 3, total - 3));
            }
        }
        return a;
    }

    /**
     * Wrist angles that make the hand's grip axis (local x, the axis the fingers curl around) point along {@code dir}.
     * {@code fore} is the forearm's world rotation (row-major 3x3). Returns {wristX, wristZ}.
     */
    public static double[] wrist(double[] fore, double[] dir) {
        double[] v = DwellerRig.applyInv(fore, dir[0], dir[1], dir[2]);   // direction in the forearm frame
        // hand axis = Rz(wz) * Rx(wx) * (0, 0, -1) for a hand twisted 90 degrees (rHandY = pi/2)
        double vz = Math.max(-1.0, Math.min(1.0, v[2]));
        double wx = Math.acos(-vz);
        double s = Math.sin(wx);
        double wz = s < 1e-4 ? 0.0 : Math.atan2(-v[0], v[1]);
        return new double[]{wx, wz};
    }
}
