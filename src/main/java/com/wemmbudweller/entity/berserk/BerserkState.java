package com.wemmbudweller.entity.berserk;

/**
 * The Berserker state machine. The id is what is synced to the clients (together with the world-time stamp at which
 * the state began), so the server timeline and every client's animation run off the same clock.
 *
 * <pre>
 *  TRANSFORM (exactly 30 ticks = 1.5 s) -> CHASE
 *  CHASE  -> HEAVY_PUNCH | DOUBLE_SMASH | RAGE_SWING | GRAB_SLAM | GROUND_POUND | RAGE_LUNGE | FERAL_SPRINT | RAGE_ROAR | STARE
 *  every attack / special -> RECOVERY -> CHASE
 * </pre>
 *
 * {@code duration} is the fixed length in ticks of a timed state (0 = open ended); {@code impact} is the tick of the animation
 * on which damage is dealt (-1 = none, see {@link BerserkMove} for the attacks with a damage window).
 */
public enum BerserkState {
    NONE(0, 0, -1, false),
    TRANSFORM(1, BerserkScream.TICKS, -1, false),
    CHASE(2, 0, -1, true),
    HEAVY_PUNCH(3, 16, 12, false),
    DOUBLE_SMASH(4, 26, 18, false),
    RAGE_SWING(5, 22, 14, false),
    GRAB_SLAM(6, 38, 29, false),
    RECOVERY(7, 0, -1, false),
    GROUND_POUND(8, 34, 22, false),
    RAGE_LUNGE(9, 24, 13, false),
    FERAL_SPRINT(10, 0, -1, true),
    RAGE_ROAR(11, 30, -1, false),
    STARE(12, 40, -1, false);

    public final int id;
    public final int duration;
    public final int impact;
    /** True while the continuous chase scream is audible and the mouth is held at the full screaming stretch. */
    public final boolean chaseScream;

    BerserkState(int id, int duration, int impact, boolean chaseScream) {
        this.id = id;
        this.duration = duration;
        this.impact = impact;
        this.chaseScream = chaseScream;
    }

    private static final BerserkState[] BY_ID = new BerserkState[values().length];
    static { for (BerserkState s : values()) BY_ID[s.id] = s; }

    public static BerserkState byId(int id) { return id >= 0 && id < BY_ID.length ? BY_ID[id] : NONE; }

    /** One of the unarmed attacks / specials that stands still (or lunges) and ends in a recovery. */
    public boolean isMove() {
        return switch (this) {
            case HEAVY_PUNCH, DOUBLE_SMASH, RAGE_SWING, GRAB_SLAM, GROUND_POUND, RAGE_LUNGE -> true;
            default -> false;
        };
    }

    /** Moving states: the legs run (the run phase follows the real speed). */
    public boolean isRunning() { return this == CHASE || this == FERAL_SPRINT; }
}
