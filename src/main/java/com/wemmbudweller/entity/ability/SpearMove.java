package com.wemmbudweller.entity.ability;

/**
 * The spear attacks. Each one borrows the full-body timeline of a flail {@link AttackType} (so the legs, spine, head
 * and the face distortion windows keep working) and adds its own hand/spear orientation in {@link SpearPose}.
 * The throw "impact" tick is the release tick of the spear.
 */
public enum SpearMove {
    DIAMOND_THRUST(0, AttackType.FORWARD, Weapon.DIAMOND, 25),
    DIAMOND_DASH(1, AttackType.RUNNING, Weapon.DIAMOND, 100),
    DIAMOND_THROW(2, AttackType.FORWARD, Weapon.DIAMOND, 140),
    NETHERITE_IMPALE(3, AttackType.OVERHEAD, Weapon.NETHERITE, 70),
    NETHERITE_THROW(4, AttackType.FORWARD, Weapon.NETHERITE, 130),
    SHADOW_DASH(5, AttackType.RUNNING, Weapon.NETHERITE, 110);

    public final int id;
    public final AttackType body;
    public final int weapon;
    public final int baseCooldown;

    SpearMove(int id, AttackType body, int weapon, int baseCooldown) {
        this.id = id;
        this.body = body;
        this.weapon = weapon;
        this.baseCooldown = baseCooldown;
    }

    public boolean isThrow() { return this == DIAMOND_THROW || this == NETHERITE_THROW; }

    public boolean isDash() { return this == DIAMOND_DASH || this == SHADOW_DASH; }

    public int total() { return body.total; }

    public int impact() { return body.firstImpact(); }

    /**
     * Moves that fit each steady posture (measured offline against the hit box and the floor): the thrust works all the
     * way down to a crawl, the dashes up to a deep crouch. Throws and the overhead impale need standing room.
     */
    public static boolean allowedCrouched(SpearMove m, float depth) {
        if (depth <= 0.02F) return true;
        int tier = Math.round(depth);
        if (Math.abs(depth - tier) > 0.05F) return false;
        return switch (tier) {
            case 1, 2 -> m == DIAMOND_THRUST || m.isDash();
            case 3 -> m == DIAMOND_THRUST;
            default -> false;
        };
    }

    public static SpearMove byId(int id) {
        for (SpearMove m : values()) if (m.id == id) return m;
        return null;
    }
}
