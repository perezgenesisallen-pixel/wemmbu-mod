package com.wemmbudweller.entity.ability;

/** Which weapon the Dweller currently holds (synced as an int). The crooked flail is always the default. */
public final class Weapon {
    public static final int FLAIL = 0, DIAMOND = 1, NETHERITE = 2;

    private Weapon() {}

    /**
     * One weapon-selection roll, a single random number so the outcomes are mutually exclusive:
     * [0, diamond) = diamond spear, [diamond, diamond + netherite) = netherite spear, the rest = no spear.
     */
    public static int roll(double r, double diamondChance, double netheriteChance) {
        if (r < diamondChance) return DIAMOND;
        if (r < diamondChance + netheriteChance) return NETHERITE;
        return FLAIL;
    }
}
