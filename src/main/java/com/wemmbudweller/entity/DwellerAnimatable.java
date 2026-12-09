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
}
