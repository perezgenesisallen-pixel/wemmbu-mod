package com.wemmbudweller.sound;

/** Bit flags of a PLAY message (see DwellerSoundPacket). */
public final class SoundFlags {
    /** The file already has its own fade at the end: do not apply the client tail fade on top of it. */
    public static final int NO_TAIL = 1;
    /** Gapless loop done by the sound engine itself (looping=true, delay 0, static buffer) instead of the crossfaded restart. */
    public static final int ENGINE_LOOP = 2;

    private SoundFlags() {}
}
