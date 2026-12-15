package com.wemmbudweller.entity.berserk;

/**
 * Bits of the synced Berserker flags. Kept in their own tiny class (compile-time constants only) so the client model and
 * renderer can read them without touching the server-side controller.
 */
public final class BerserkFlags {
    private BerserkFlags() {}

    /** Rolled once at activation (50 %): both eyes glow red for the whole encounter. */
    public static final int RED_EYES = 1;
    /** Rolled once at activation (25 %): the head shakes violently for the whole encounter. */
    public static final int HEAD_SHAKE = 2;
    /** The continuous chase scream is playing (and the mouth is held at the full screaming stretch). */
    public static final int SCREAMING = 4;
    /** Unnatural head tracking window: the head follows the player while the body runs another line. */
    public static final int HEAD_FREE = 8;
    /** Bits 4-5: how high a grabbed victim can be lifted (0..3), chosen from the free space above him. */
    public static final int LIFT_SHIFT = 4;
    public static final int LIFT_MASK = 0x30;

    /** How much of the full lift a held victim gets per lift tier (0 = he stays at the height he was grabbed, 1 = the hands lift him all the way). */
    public static final float[] LIFT_FRACTION = {0.0F, 0.35F, 0.7F, 1.0F};

    public static int liftTier(int flags) { return (flags & LIFT_MASK) >> LIFT_SHIFT; }

    public static int withLift(int flags, int tier) { return (flags & ~LIFT_MASK) | ((Math.max(0, Math.min(3, tier)) << LIFT_SHIFT) & LIFT_MASK); }

    public static boolean has(int flags, int bit) { return (flags & bit) != 0; }
}
