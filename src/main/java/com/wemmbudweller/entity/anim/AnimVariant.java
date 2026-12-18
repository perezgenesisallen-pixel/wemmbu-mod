package com.wemmbudweller.entity.anim;

/**
 * The animation variants that play on top of the Dweller's base animation (idle, walk, chase, hurt). The id is what
 * is synced to clients; the duration is shared by the server (when the variant ends) and the client pose
 * ({@link VariantPose}, which fades each variant in and out inside that time). Attack variants are not listed here: they
 * are {@link com.wemmbudweller.entity.ability.AttackType} entries, because their timing also drives damage.
 *
 * Plain Java, no Minecraft classes, so the selection rules and the poses are tested offline (tools/variant_preview).
 */
public enum AnimVariant {
    NONE(0, Category.NONE, 0, 0, 0, 0, 0),

    // ---- idle: he stands still, something small and wrong happens
    IDLE_TILT_BREATHE(1, Category.IDLE, 150, 360, 10, 14, 24),
    IDLE_LOOK_AROUND(2, Category.IDLE, 170, 420, 10, 8, 14),
    IDLE_SHOULDER_TWITCH(3, Category.IDLE, 120, 300, 10, 6, 14),
    IDLE_NECK_BEND(4, Category.IDLE, 170, 480, 8, 30, 36),
    IDLE_STILL_SNAP(5, Category.IDLE, 120, 420, 9, 10, 8),
    IDLE_TRACK_PLAYER(6, Category.IDLE, 160, 440, 10, 20, 24),

    // ---- walk: a gait style that holds for several seconds
    WALK_TALL(10, Category.WALK, 220, 300, 10, 20, 20),
    WALK_CROOKED(11, Category.WALK, 220, 300, 10, 20, 20),
    WALK_STALK_LEAN(12, Category.WALK, 240, 360, 10, 24, 24),
    WALK_HEAD_TWITCH(13, Category.WALK, 260, 300, 10, 14, 20),
    WALK_HEAVY(14, Category.WALK, 220, 300, 10, 18, 20),

    // ---- chase
    CHASE_SPRINT(20, Category.CHASE, 120, 160, 10, 10, 14),
    CHASE_ARM_SWING(21, Category.CHASE, 120, 160, 10, 10, 14),
    CHASE_LEAN_AGGRO(22, Category.CHASE, 130, 160, 10, 10, 14),
    CHASE_BURST(23, Category.CHASE, 44, 200, 8, 4, 16),
    CHASE_TILT(24, Category.CHASE, 34, 200, 9, 4, 6),

    // ---- hurt reactions (a hit interrupts idle / walk / chase variants, never an attack)
    HURT_RECOIL(30, Category.HURT, 26, 0, 10, 1, 8),
    HURT_SHOULDER(31, Category.HURT, 28, 0, 10, 1, 4),
    HURT_HEAD_SNAP(32, Category.HURT, 32, 0, 10, 1, 8),
    HURT_STAGGER(33, Category.HURT, 36, 0, 8, 1, 8),
    HURT_LEAN(34, Category.HURT, 42, 0, 8, 1, 6),
    HURT_HEAD_SHAKE(35, Category.HURT, 36, 0, 10, 1, 6),

    // ---- hostile reactions to another mob (never drawn at random: started by the mob-retaliation controller)
    REACT_ALERT(40, Category.REACT, 38, 0, 1, 6, 10),
    REACT_RAGE(41, Category.REACT, 46, 0, 1, 5, 10);

    public enum Category { NONE, IDLE, WALK, CHASE, HURT, REACT }

    public final int id;
    public final Category category;
    /** Length in ticks (the pose envelope fades in and out inside it). */
    public final int duration;
    /** Ticks before this same variant may be picked again. */
    public final int cooldown;
    /** Relative chance inside its category. */
    public final int weight;
    /** Fade in / fade out ticks of the pose envelope. */
    public final int fadeIn, fadeOut;

    AnimVariant(int id, Category category, int duration, int cooldown, int weight, int fadeIn, int fadeOut) {
        this.id = id;
        this.category = category;
        this.duration = duration;
        this.cooldown = cooldown;
        this.weight = weight;
        this.fadeIn = fadeIn;
        this.fadeOut = fadeOut;
    }

    private static final AnimVariant[] BY_ID = new AnimVariant[64];

    static {
        for (AnimVariant v : values()) BY_ID[v.id] = v;
    }

    public static AnimVariant byId(int id) {
        return id > 0 && id < BY_ID.length && BY_ID[id] != null ? BY_ID[id] : NONE;
    }

    /** Smooth 0..1..0 envelope for a time t (ticks since the variant started). */
    public float envelope(float t) {
        if (this == NONE || t < 0.0F || t >= duration) return 0.0F;
        float in = fadeIn <= 0 ? 1.0F : Math.min(1.0F, t / fadeIn);
        float out = fadeOut <= 0 ? 1.0F : Math.min(1.0F, (duration - t) / fadeOut);
        in = in * in * (3.0F - 2.0F * in);
        out = out * out * (3.0F - 2.0F * out);
        return in * out;
    }
}
