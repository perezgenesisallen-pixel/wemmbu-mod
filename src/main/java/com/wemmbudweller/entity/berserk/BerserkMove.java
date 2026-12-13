package com.wemmbudweller.entity.berserk;

/**
 * Timeline, reach and selection rules of the unarmed Berserker moves. Pure Java: the server uses it for damage timing and
 * target selection, the pose code ({@code BerserkPose}) uses the same numbers for the animation, so the hit lands on the frame
 * where the animation shows the impact.
 *
 * All times are ticks since the move's state began (20 ticks = 1 s).
 */
public final class BerserkMove {
    private BerserkMove() {}

    // ------------------------------------------------------------------ Heavy Punch (16 ticks)
    /** wind-up ends, the strike starts */
    public static final int PUNCH_WIND = 9;
    /** the fist arrives: damage is dealt on this tick */
    public static final int PUNCH_HIT = 12;
    public static final double PUNCH_RANGE = 4.4D, PUNCH_ARC = 0.62D;   // arc = half angle in radians

    // ------------------------------------------------------------------ Double-Arm Smash (26 ticks)
    public static final int SMASH_RAISE = 15, SMASH_SLAM = 16, SMASH_HIT = 18;
    public static final double SMASH_RANGE = 4.8D, SMASH_ARC = 0.85D;

    // ------------------------------------------------------------------ Rage Swing (22 ticks)
    public static final int SWING_WIND = 9, SWING_END = 18, SWING_FROM = 11, SWING_TO = 17, SWING_HIT = 14;
    public static final double SWING_RANGE = 4.7D;
    /** the arms start this far to his right and end as far to his left (radians from straight ahead) */
    public static final float SWING_SPAN = 1.5F;

    /** Direction of the sweeping arms relative to his facing in radians (+ = to his right), for a Rage Swing at tick {@code t}. */
    public static float swingAngle(float t) {
        float f = ease((t - SWING_WIND) / (float) (SWING_END - SWING_WIND));
        return SWING_SPAN - 2.0F * SWING_SPAN * f;
    }

    // ------------------------------------------------------------------ Grab / Body Slam (38 ticks)
    public static final int GRAB_REACH = 8, GRAB_CHECK = 9, GRAB_LIFT_END = 24, GRAB_SLAM_START = 26, GRAB_HIT = 29;
    public static final double GRAB_RANGE = 3.6D, GRAB_ARC = 0.75D;

    /** Height of a victim's feet above his feet at the moment he is grabbed (the hands hold him around the chest). */
    public static final float GRAB_BASE_HEIGHT = 0.35F;

    /** Where the held victim's feet are relative to his feet (forward blocks, height blocks) while he lifts and slams. Result: {forward, height}. */
    public static float[] grabHold(float t) {
        float f, h;
        if (t <= GRAB_CHECK) {
            f = 2.0F;
            h = GRAB_BASE_HEIGHT;
        } else if (t <= GRAB_LIFT_END) {
            float e = ease((t - GRAB_CHECK) / (float) (GRAB_LIFT_END - GRAB_CHECK));
            f = 2.0F - 1.45F * e;
            h = GRAB_BASE_HEIGHT + (3.7F - GRAB_BASE_HEIGHT) * e;
        } else if (t <= GRAB_SLAM_START) {
            f = 0.55F;
            h = 3.7F;
        } else {
            float e = ease((t - GRAB_SLAM_START) / (float) (GRAB_HIT - GRAB_SLAM_START));
            f = 0.55F + 2.15F * e;
            h = 3.7F - 3.6F * e;
        }
        return new float[]{f, h};
    }

    // ------------------------------------------------------------------ Ground Pound (34 ticks)
    public static final int POUND_RAISE = 20, POUND_HIT = 22;
    public static final double POUND_RADIUS = 7.5D;

    // ------------------------------------------------------------------ Rage Lunge (24 ticks)
    public static final int LUNGE_CROUCH = 9, LUNGE_FROM = 11, LUNGE_TO = 17, LUNGE_HIT = 13;
    public static final double LUNGE_RANGE = 3.4D, LUNGE_ARC = 0.75D;

    // ------------------------------------------------------------------ choosing a move
    /** Cooldowns in ticks after a move was used. */
    public static int cooldown(BerserkState s) {
        return switch (s) {
            case HEAVY_PUNCH -> 30;
            case DOUBLE_SMASH -> 120;
            case RAGE_SWING -> 70;
            case GRAB_SLAM -> 260;
            case GROUND_POUND -> 340;
            case RAGE_LUNGE -> 170;
            case RAGE_ROAR -> 520;
            case STARE -> 700;
            case FERAL_SPRINT -> 420;
            default -> 0;
        };
    }

    /** Ticks of {@link BerserkState#RECOVERY} after a move (the heavier the move the longer he is open). */
    public static int recovery(BerserkState s) {
        return switch (s) {
            case HEAVY_PUNCH -> 12;
            case DOUBLE_SMASH -> 18;
            case RAGE_SWING -> 14;
            case GRAB_SLAM -> 16;
            case GROUND_POUND -> 24;
            case RAGE_LUNGE -> 20;
            default -> 10;
        };
    }

    /** Random source shared with the tracker (so both can be driven by a fixed seed in the tests). */
    public interface Choice { int nextInt(int bound); }

    private static final BerserkState[] CLOSE = {BerserkState.GRAB_SLAM, BerserkState.HEAVY_PUNCH, BerserkState.DOUBLE_SMASH,
            BerserkState.RAGE_SWING, BerserkState.GROUND_POUND, BerserkState.RAGE_LUNGE};

    /** Base weight of a move at this distance (0 = not in reach). */
    public static int weight(BerserkState s, double dist) {
        return switch (s) {
            case GRAB_SLAM -> dist <= 3.4D ? 16 : 0;
            case HEAVY_PUNCH -> dist <= 4.2D ? 30 : 0;
            case DOUBLE_SMASH -> dist <= 4.6D ? 22 : 0;
            case RAGE_SWING -> dist <= 4.5D ? 24 : 0;
            case GROUND_POUND -> dist <= 6.0D ? (dist <= 4.0D ? 12 : 7) : 0;
            case RAGE_LUNGE -> dist >= 5.0D && dist <= 11.0D ? 34 : 0;
            default -> 0;
        };
    }

    /**
     * Chooses the next attack for a player {@code dist} blocks away, or {@link BerserkState#NONE} if nothing fits. Moves on cooldown are
     * out; the move used last time is strongly discouraged and the one before it a little, so the same attack is not repeated
     * constantly (it can still happen when it is the only one in reach).
     *
     * @param cooldowns ticks left per state id ({@link BerserkState#id})
     */
    public static BerserkState pick(double dist, int[] cooldowns, BerserkState last, BerserkState beforeLast, Choice rng) {
        int[] w = new int[CLOSE.length];
        int total = 0;
        for (int i = 0; i < CLOSE.length; i++) {
            BerserkState s = CLOSE[i];
            int base = cooldowns[s.id] > 0 ? 0 : weight(s, dist);
            if (base > 0) {
                if (s == last) base = Math.max(1, base * 15 / 100);
                else if (s == beforeLast) base = Math.max(1, base * 55 / 100);
            }
            w[i] = base;
            total += base;
        }
        if (total <= 0) return BerserkState.NONE;
        int r = rng.nextInt(total);
        for (int i = 0; i < CLOSE.length; i++) {
            if ((r -= w[i]) < 0) return CLOSE[i];
        }
        return BerserkState.NONE;
    }

    private static float ease(float x) {
        x = x < 0.0F ? 0.0F : Math.min(x, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }
}
