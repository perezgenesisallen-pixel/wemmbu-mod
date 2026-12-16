package com.wemmbudweller.entity.ability;

/**
 * The flail attacks. Timings are in ticks since the attack started and are shared by the server
 * (damage, movement, sounds) and the client model (pose keyframes in {@link FlailPose}).
 */
public enum AttackType {
    //            id total impact ticks      swing-sound ticks  heavy  planted(feet stay put)
    FORWARD(0, 31, new int[]{13}, new int[]{10}, false, true),
    OVERHEAD(1, 50, new int[]{25}, new int[]{22}, true, true),
    RUNNING(2, 38, new int[]{17}, new int[]{14}, false, false),
    HORIZONTAL(3, 38, new int[]{18}, new int[]{14}, false, true),
    COMBO(4, 62, new int[]{9, 20, 38}, new int[]{7, 16, 34}, true, true),
    AMBUSH(5, 46, new int[]{25}, new int[]{22}, true, false),
    LEAP(6, 46, new int[]{26}, new int[]{22}, true, false),

    // ---- attack variants added in v1.8 (animation variants). Each has its own timing, body movement, weapon path and impact tick(s); the original attacks above are untouched.
    /** Fast overhead swing: the flail is whirled over the head, then chopped forward. */
    OVERHEAD_WHIRL(7, 40, new int[]{22}, new int[]{9, 18}, false, true, true),
    /** Horizontal reaping sweep: backhand across the body to the right, then a forehand return (two hits). */
    REAPER_SWEEP(8, 50, new int[]{16, 31}, new int[]{13, 28}, false, true, true),
    /** Heavy downward strike: he rises tall, the flail shakes overhead, then the whole body folds down onto it. */
    HAMMER_DROP(9, 60, new int[]{36}, new int[]{31}, true, true, true),
    /** Sideways crooked swing: the spine bends into an S, knees give way alternately, diagonal low-to-high swing. */
    CROOKED_SWING(10, 42, new int[]{20}, new int[]{16}, false, true, true),
    /** Sudden lunging attack: a coil and an explosive lunge with the flail thrust straight out. */
    LUNGE_STAB(11, 30, new int[]{11}, new int[]{8}, false, false, true),
    /** Two-handed powerful strike: the left hand takes the handle, torso arches back, both arms smash down. */
    TWO_HAND_SMASH(12, 58, new int[]{31}, new int[]{27}, true, true, true),
    /** Delayed attack with an unnatural wind-up: a long, trembling, lolling-headed pause, then a sudden strike. */
    DELAYED_WINDUP(13, 68, new int[]{47}, new int[]{43}, false, true, true),
    /** Quick surprise attack: almost no wind-up, a short lash. */
    SNAP_STRIKE(14, 22, new int[]{6}, new int[]{3}, false, true, true);

    /** Extra ticks of stumbling when the final impact hit nothing. */
    public static final int MISS_TICKS = 30;

    public final int id;
    public final int total;
    public final int[] impacts;
    public final int[] swingTicks;
    public final boolean heavy;
    public final boolean planted;
    /** True for the v1.8 attack variants: their extra body channels ({@link AttackExtras}) are applied on top of the {@link FlailPose} keys. */
    public final boolean extras;

    AttackType(int id, int total, int[] impacts, int[] swingTicks, boolean heavy, boolean planted) { this(id, total, impacts, swingTicks, heavy, planted, false); }

    AttackType(int id, int total, int[] impacts, int[] swingTicks, boolean heavy, boolean planted, boolean extras) {
        this.extras = extras;
        this.id = id;
        this.total = total;
        this.impacts = impacts;
        this.swingTicks = swingTicks;
        this.heavy = heavy;
        this.planted = planted;
    }

    /**
     * The moves that fit each posture (measured offline over the whole animation against the hit box and the floor,
     * see tools/crouch_preview): crouched he lunges and jabs, in a deep crouch he can also swing the flail over his
     * shoulder, crawling he only has the short low forward jab. The wide swings, the combo and the leap need standing
     * room. Only the steady postures (0, 1, 2, 3) count: during a transition he does not attack.
     */
    public boolean allowedCrouched(float depth) {
        if (depth <= 0.02F) return true;
        int tier = Math.round(depth);
        if (Math.abs(depth - tier) > 0.05F) return false;
        return switch (tier) {
            case 1 -> this == FORWARD || this == RUNNING || this == AMBUSH;
            case 2 -> this == FORWARD || this == OVERHEAD || this == RUNNING || this == AMBUSH;
            case 3 -> this == FORWARD;
            default -> false;
        };
    }

    public int firstImpact() { return impacts[0]; }

    public int lastImpact() { return impacts[impacts.length - 1]; }

    /** Tick at which a missed attack leaves the normal timeline and starts to stumble. */
    public int missStart() { return lastImpact() + 4; }

    public int totalFor(boolean missed) { return missed ? Math.max(total, missStart() + MISS_TICKS) : total; }

    public static AttackType byId(int id) {
        for (AttackType t : values()) if (t.id == id) return t;
        return FORWARD;
    }
}
