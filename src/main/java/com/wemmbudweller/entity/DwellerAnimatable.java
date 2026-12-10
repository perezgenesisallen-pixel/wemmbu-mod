package com.wemmbudweller.entity;

import com.wemmbudweller.entity.ability.AttackType;

/** Everything the shared client model needs to animate either entity type. */
public interface DwellerAnimatable {
    DwellerState getDwellerState();

    /** Attack tick, or -1 when not attacking. */
    int getAttackTick();

    default AttackType getAttackType() { return AttackType.FORWARD; }

    /** True once the last impact of the current attack hit nothing (stumble + recovery animation). */
    default boolean isAttackMissed() { return false; }

    int getTwitchTicks();

    int getGlitchTicks();

    boolean isHuntingMode();

    /** True for the entity that owns the animated face system (the real Dweller, not the decoys). */
    default boolean hasFaceSystem() { return false; }

    /** World game time at which the current AI state began (synced, so every client agrees). */
    default long getStateSince() { return 0L; }

    /** World game time at which the current hunt began, or -1 when not hunting. */
    default long getHuntSince() { return -1L; }

    /** World game time at which the despawn fade began, or -1 when he is not fading out. */
    default long getFadeSince() { return -1L; }
}
