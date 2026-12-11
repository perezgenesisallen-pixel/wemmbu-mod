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
    LEAP(6, 46, new int[]{26}, new int[]{22}, true, false);

    /** Extra ticks of stumbling when the final impact hit nothing. */
    public static final int MISS_TICKS = 30;

    public final int id;
    public final int total;
    public final int[] impacts;
    public final int[] swingTicks;
    public final boolean heavy;
    public final boolean planted;

    AttackType(int id, int total, int[] impacts, int[] swingTicks, boolean heavy, boolean planted) {
        this.id = id;
        this.total = total;
        this.impacts = impacts;
        this.swingTicks = swingTicks;
        this.heavy = heavy;
        this.planted = planted;
    }

    /** Attacks whose body and flail stay below the crouched hit box (the running lunge and the ambush rush); the others swing overhead. */
    public boolean allowedCrouched(float depth) {
        if (depth <= 0.02F) return true;
        return depth <= 1.5F && (this == RUNNING || this == AMBUSH);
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
