package com.wemmbudweller.sound;

/**
 * Logical sound lanes of one Dweller. Each lane holds at most one active sound on the client:
 * starting a new sound on a lane fades the previous one out instead of cutting it or stacking a duplicate.
 */
public enum SoundChannel {
    BREATH(true), STALK(true), DISTORT(true), CHAIN(true),
    VOICE(false), EFFECT(false),
    /** Berserker chase scream: an engine-looped, gapless loop that the Berserker controller starts and stops explicitly. */
    RAGE_LOOP(true),
    /** Berserker one-shot screams (activation scream and rage roar): played untouched, no fades. */
    SCREAM(false),
    /** Sound library loops (idle bed, chase pounding): engine loops, on their own lanes so they never cut the original loops. Appended last so the ids of the other lanes do not change. */
    LIB_IDLE(true), LIB_CHASE(true);

    public final boolean loop;

    SoundChannel(boolean loop) { this.loop = loop; }

    public static SoundChannel byId(int id) {
        SoundChannel[] v = values();
        return id >= 0 && id < v.length ? v[id] : EFFECT;
    }
}
