package com.wemmbudweller.sound;

/**
 * Logical sound lanes of one Dweller. Each lane holds at most one active sound on the client:
 * starting a new sound on a lane fades the previous one out instead of cutting it or stacking a duplicate.
 */
public enum SoundChannel {
    BREATH(true), STALK(true), DISTORT(true), CHAIN(true),
    VOICE(false), EFFECT(false);

    public final boolean loop;

    SoundChannel(boolean loop) { this.loop = loop; }

    public static SoundChannel byId(int id) {
        SoundChannel[] v = values();
        return id >= 0 && id < v.length ? v[id] : EFFECT;
    }
}
