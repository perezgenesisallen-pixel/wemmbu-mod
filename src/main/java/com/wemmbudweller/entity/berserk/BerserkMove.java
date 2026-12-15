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
    /**
     * Reach (blocks from his feet to the victim's nearest side, measured at the impact tick) and half angle in radians. The reach is the
     * length the fist really has in the animation at that tick (ReachCheck: 2.09 blocks) plus a small allowance, because he also steps
     * into the punch.
     */
    public static final double PUNCH_RANGE = 2.7D, PUNCH_ARC = 0.62D;
    /** he steps into the punch with this speed (blocks per tick) from the wind-up to the impact */
    public static final double PUNCH_STEP = 0.28D;
    /** where the fist is at the impact (blocks ahead of his feet): the dust of the punch is put here */
    public static final double PUNCH_IMPACT = 2.1D;

    // ------------------------------------------------------------------ Double-Arm Smash (26 ticks)
    public static final int SMASH_RAISE = 15, SMASH_SLAM = 16, SMASH_HIT = 18;
    /** the overhead slam lands about 1.7 blocks ahead of his feet (ReachCheck), he steps into it */
    public static final double SMASH_RANGE = 2.5D, SMASH_ARC = 0.85D;
    public static final double SMASH_STEP = 0.24D;
    /** where the fists hit the ground (blocks ahead of his feet): the dust and sparks of the impact are put here */
    public static final double SMASH_IMPACT = 1.7D;

    // ------------------------------------------------------------------ Rage Swing (22 ticks)
    public static final int SWING_WIND = 9, SWING_END = 18, SWING_FROM = 11, SWING_TO = 17, SWING_HIT = 14;
    public static final double SWING_RANGE = 3.0D;
    public static final double SWING_STEP = 0.12D;
    /** the arms start this far to his right and end as far to his left (radians from straight ahead) */
    public static final float SWING_SPAN = 1.5F;

    /** Direction of the sweeping arms relative to his facing in radians (+ = to his right), for a Rage Swing at tick {@code t}. */
    public static float swingAngle(float t) {
        float f = ease((t - SWING_WIND) / (float) (SWING_END - SWING_WIND));
        return SWING_SPAN - 2.0F * SWING_SPAN * f;
    }

    // ------------------------------------------------------------------ Grab / Body Slam (38 ticks)
    public static final int GRAB_REACH = 8, GRAB_CHECK = 9, GRAB_LIFT_END = 24, GRAB_SLAM_START = 26, GRAB_HIT = 29;
    /** he lunges into the grab with this speed from tick 3 to the grab; the hands then hold the victim (see {@code BerserkHold}) */
    public static final double GRAB_RANGE = 3.0D, GRAB_ARC = 0.75D;
    public static final double GRAB_STEP = 0.25D;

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
            case HEAVY_PUNCH -> dist <= 3.8D ? 30 : 0;
            case DOUBLE_SMASH -> dist <= 3.4D ? 22 : 0;
            case RAGE_SWING -> dist <= 3.6D ? 24 : 0;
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
