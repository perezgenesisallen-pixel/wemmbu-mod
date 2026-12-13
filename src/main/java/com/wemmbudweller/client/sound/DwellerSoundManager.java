package com.wemmbudweller.client.sound;

import com.wemmbudweller.config.WemmbuClientConfig;
import com.wemmbudweller.sound.SoundChannel;
import com.wemmbudweller.sound.SoundFlags;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Client registry of the Dweller's sounds: at most one live instance per (entity, lane).
 * New sound on a lane = old one fades out; same looping sound again = ignored (no duplicates);
 * entity gone = looping lanes fade out over the despawn fade; loops are crossfaded at the end of the file
 * (or, for engine loops, looped gaplessly by the sound engine).
 */
public final class DwellerSoundManager {
    private static final class Lane {
        DwellerSoundInstance current;
        SoundEvent event;
        float volume, pitch;
        boolean engineLoop, noTail;
    }

    private static final Map<Long, Lane> LANES = new HashMap<>();

    private DwellerSoundManager() {}

    private static long key(int entityId, SoundChannel ch) { return ((long) entityId << 8) | ch.ordinal(); }

    private static int ticks(net.minecraftforge.common.ForgeConfigSpec.IntValue v) { return v.get(); }

    public static void play(int entityId, SoundChannel ch, SoundEvent ev, float vol, float pitch, double x, double y, double z) {
        play(entityId, ch, ev, vol, pitch, x, y, z, -1, 0);
    }

    /** @param fadeIn fade-in ticks, -1 = client config default. @param flags {@link SoundFlags} */
    public static void play(int entityId, SoundChannel ch, SoundEvent ev, float vol, float pitch, double x, double y, double z,
                            int fadeIn, int flags) {
        Lane lane = LANES.computeIfAbsent(key(entityId, ch), k -> new Lane());
        DwellerSoundInstance cur = lane.current;
        boolean live = cur != null && !cur.isStopped();
        if (ch.loop && live && !cur.isFading() && ev.equals(lane.event)) {
            cur.setBaseVolume(vol);                     // same loop already playing: just retune, never duplicate
            lane.volume = vol; lane.pitch = pitch;
            return;
        }
        if (live) cur.fadeOut(ticks(WemmbuClientConfig.SOUND_FADE_OUT_TICKS));   // replaced: fade, don't cut
        lane.engineLoop = (flags & SoundFlags.ENGINE_LOOP) != 0;
        lane.noTail = (flags & SoundFlags.NO_TAIL) != 0;
        start(lane, ev, ch, entityId, vol, pitch, x, y, z, fadeIn >= 0 ? fadeIn : ticks(WemmbuClientConfig.SOUND_FADE_IN_TICKS));
    }

    private static void start(Lane lane, SoundEvent ev, SoundChannel ch, int entityId, float vol, float pitch,
                              double x, double y, double z, int fadeIn) {
        lane.event = ev; lane.volume = vol; lane.pitch = pitch;
        int tail = lane.noTail ? 0 : ticks(WemmbuClientConfig.SOUND_TAIL_FADE_TICKS);
        lane.current = new DwellerSoundInstance(ev, ch, entityId, vol, pitch, x, y, z, fadeIn, tail, lane.engineLoop);
        Minecraft.getInstance().getSoundManager().play(lane.current);
    }

    /** Fade one lane out. {@code despawn} selects the (usually longer) despawn duration. */
    public static void stop(int entityId, SoundChannel ch, boolean despawn) {
        stop(entityId, ch, ticks(despawn ? WemmbuClientConfig.SOUND_DESPAWN_FADE_TICKS : WemmbuClientConfig.SOUND_FADE_OUT_TICKS));
    }

    /** Fade one lane out over {@code fadeTicks} (-1 = the client config default). */
    public static void stop(int entityId, SoundChannel ch, int fadeTicks) {
        Lane lane = LANES.get(key(entityId, ch));
        if (lane == null || lane.current == null) return;
        lane.current.fadeOut(fadeTicks >= 0 ? fadeTicks : ticks(WemmbuClientConfig.SOUND_FADE_OUT_TICKS));
        lane.event = null;
    }

    public static void stopAll(int entityId, boolean despawn) {
        for (SoundChannel ch : SoundChannel.values()) stop(entityId, ch, despawn);
    }

    public static void stopAll(int entityId, int fadeTicks) {
        for (SoundChannel ch : SoundChannel.values()) stop(entityId, ch, fadeTicks);
    }

    public static void clear() {
        for (Lane l : LANES.values()) if (l.current != null) Minecraft.getInstance().getSoundManager().stop(l.current);
        LANES.clear();
    }

    /** Called every client tick. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { if (!LANES.isEmpty()) clear(); return; }
        int cross = ticks(WemmbuClientConfig.SOUND_TAIL_FADE_TICKS);
        Iterator<Map.Entry<Long, Lane>> it = LANES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Lane> en = it.next();
            Lane lane = en.getValue();
            DwellerSoundInstance cur = lane.current;
            if (cur == null) { it.remove(); continue; }
            if (cur.isStopped() && (lane.event == null || !cur.channel.loop)) { it.remove(); continue; }
            // a one-shot that played to its end is no longer registered with the engine: forget the lane
            if (!cur.channel.loop && cur.age() > 4 && !mc.getSoundManager().isActive(cur)) { it.remove(); continue; }
            int entityId = (int) (en.getKey() >> 8);
            Entity e = mc.level.getEntity(entityId);
            boolean gone = e == null || e.isRemoved();
            if (gone) {
                // entity despawned / unloaded: looping lanes fade out smoothly, one-shots finish on their own
                if (cur != null && cur.channel.loop && !cur.isFading()) {
                    cur.fadeOut(ticks(WemmbuClientConfig.SOUND_DESPAWN_FADE_TICKS));
                    lane.event = null;
                }
                continue;
            }
            if (cur != null && cur.channel.loop && lane.event != null && !cur.isFading()) {
                if (lane.engineLoop) {
                    // gapless engine loop: nothing to restart, except when the engine dropped it (source limit, reload)
                    if (cur.age() > 10 && !mc.getSoundManager().isActive(cur)) {
                        start(lane, lane.event, cur.channel, entityId, lane.volume, lane.pitch, e.getX(), e.getY() + 1.5, e.getZ(), 2);
                    }
                } else {
                    // seamless loop: start the next pass while the current one is in its tail fade
                    int left = cur.remainingTicks();
                    if (left >= 0 && left <= Math.max(1, cross)) {
                        start(lane, lane.event, cur.channel, entityId, lane.volume, lane.pitch, e.getX(), e.getY() + 1.5, e.getZ(), Math.max(1, cross));
                    }
                }
            } else if (cur != null && cur.isStopped() && cur.channel.loop && lane.event != null) {
                start(lane, lane.event, cur.channel, entityId, lane.volume, lane.pitch, e.getX(), e.getY() + 1.5, e.getZ(), ticks(WemmbuClientConfig.SOUND_FADE_IN_TICKS));
            }
        }
    }
}
