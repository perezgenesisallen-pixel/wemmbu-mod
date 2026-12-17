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

    /** {@link com.wemmbudweller.entity.ability.Weapon}: 0 flail, 1 diamond spear, 2 netherite spear. */
    default int getWeapon() { return 0; }

    /** World game time of the start of the last weapon switch (drives the switch animation on every client). */
    default long getWeaponSince() { return -1000L; }

    /** Id of the spear move being performed, or -1. */
    default int getSpearMoveId() { return -1; }

    /** 0 = spear in hand, 1 = thrown (hand empty), 2 = being recalled (hand open). */
    default int getSpearAway() { return 0; }

    /** Posture depth for rendering (0 standing .. 3 crawling), interpolated between ticks. */
    default float getPostureDepth(float partial) { return 0.0F; }

    /** {@link com.wemmbudweller.entity.ai.PostureController} phase: stand, notice, lowering, low, hold, rising. */
    default int getPosturePhase() { return 0; }

    /** Netherite Hunt: the enhanced, more aggressive state. */
    default boolean isFrenzy() { return false; }

    /** {@link com.wemmbudweller.entity.berserk.BerserkState} id of Berserker Fury Mode, 0 when he is not berserk. */
    default int getBerserkState() { return 0; }

    /** World game time at which the current Berserker state began (the animation clock). */
    default long getBerserkSince() { return 0L; }

    /** {@link com.wemmbudweller.entity.berserk.BerserkFlags} bits: red eyes, head shake, screaming, free head, lift tier. */
    default int getBerserkFlags() { return 0; }

    /** {@link com.wemmbudweller.entity.anim.AnimVariant} id of the idle / walk / chase / hurt variant playing now, 0 for none. */
    default int getVariantId() { return 0; }

    /** World game time at which that variant started. */
    default long getVariantSince() { return 0L; }

    /** Head aim of the variant in degrees relative to the body (toward the nearest player / the attacker). */
    default float getVariantAim() { return 0.0F; }

    /** {@link com.wemmbudweller.entity.ability.RodPose} phase of the fishing rod ability (0 = not in use). */
    default int getRodPhase() { return 0; }

    /** World game time at which that phase began. */
    default long getRodSince() { return -1000L; }
}
