package com.wemmbudweller.sound;

import com.wemmbudweller.entity.DwellerState;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.network.DwellerSoundPacket;
import com.wemmbudweller.network.ModNetwork;
import com.wemmbudweller.registry.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.EnumMap;
import java.util.Map;

/**
 * Server side of the sound system. It decides which looping lanes should currently be audible and sends
 * START/STOP messages only when something changes; the client (DwellerSoundManager) does all fading.
 */
public final class DwellerAudio {
    private record Loop(SoundEvent event, float volume, float pitch, int fade, int flags) {
        Loop(SoundEvent event, float volume, float pitch) { this(event, volume, pitch, -1, 0); }
    }

    private final WemmbuDwellerEntity mob;
    private final Map<SoundChannel, Loop> active = new EnumMap<>(SoundChannel.class);
    private int growlWait = 10;

    public DwellerAudio(WemmbuDwellerEntity mob) { this.mob = mob; }

    private void send(DwellerSoundPacket p) {
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> mob), p);
    }

    /** Re-evaluates the looping lanes (call every tick; it only acts every 10 ticks). */
    public void tick(DwellerState state, boolean hunting, boolean attacking) {
        if (mob.tickCount % 10 != 0) return;
        Map<SoundChannel, Loop> want = new EnumMap<>(SoundChannel.class);
        // while berserk the controller owns the voice: the normal breathing / stalking / chain loops stay silent
        if (!mob.isVanished() && mob.isAlive() && !mob.isBerserk()) {
            want.put(SoundChannel.BREATH, new Loop(ModSounds.BREATH.get(), hunting ? 0.9F : 0.6F, hunting ? 1.1F : 1.0F));
            if (hunting) {
                want.put(SoundChannel.DISTORT, new Loop(ModSounds.DISTORTED.get(), 0.8F, 1.0F));
                boolean moving = mob.getDeltaMovement().horizontalDistanceSqr() > 0.0006;
                if ((moving || attacking) && mob.getWeapon() == com.wemmbudweller.entity.ability.Weapon.FLAIL) want.put(SoundChannel.CHAIN, new Loop(ModSounds.CHAIN_LOOP.get(), 0.8F, 1.0F));
            } else {
                want.put(SoundChannel.STALK, new Loop(ModSounds.STALK.get(), 0.6F, 1.0F));
                if (state == DwellerState.HIDING || state == DwellerState.WATCHING || state == DwellerState.PERIPHERAL) {
                    want.put(SoundChannel.DISTORT, new Loop(ModSounds.DISTORTED.get(), 0.55F, 1.0F));
                }
            }
            // sound library loops, on their own lanes and ON TOP of the original loops: a quiet idle bed while he is not hunting, the pounding chase loop while he hunts on the move
            if (LibrarySounds.loopsOn()) {
                float v = LibrarySounds.volume();
                boolean moving = mob.getDeltaMovement().horizontalDistanceSqr() > 0.0006;
                if (!hunting) {
                    want.put(SoundChannel.LIB_IDLE, new Loop(ModSounds.LIB_IDLE.get(), 0.55F * v, 1.0F, 30, SoundFlags.ENGINE_LOOP | SoundFlags.NO_TAIL));
                } else if (moving) {
                    want.put(SoundChannel.LIB_CHASE, new Loop(ModSounds.LIB_CHASE_LOOP.get(), 0.8F * v, 1.0F, 12, SoundFlags.ENGINE_LOOP | SoundFlags.NO_TAIL));
                    if (growlWait > 0) growlWait--;
                    else if (mob.getRandom().nextInt(30) == 0) { LibrarySounds.growl(mob); growlWait = 30; }   // a growl every ~30 s on average, never closer than 15 s
                }
            }
        }
        for (SoundChannel ch : SoundChannel.values()) {
            if (!ch.loop || ch == SoundChannel.RAGE_LOOP) continue;
            Loop have = active.get(ch), need = want.get(ch);
            if (have != null && need == null) {
                send(DwellerSoundPacket.stop(mob.getId(), ch));
                active.remove(ch);
            } else if (need != null && (have == null || have.event != need.event)) {
                send(DwellerSoundPacket.playEx(mob, ch, need.event, need.volume, need.pitch, need.fade, need.flags));
                active.put(ch, need);
            }
        }
    }

    /** A one-shot on a lane. Replaces (fades out) whatever that lane was still playing. */
    public void oneShot(SoundChannel ch, SoundEvent event, float volume, float pitch) {
        if (mob.isVanished() && ch != SoundChannel.EFFECT) return;
        send(DwellerSoundPacket.play(mob, ch, event, volume, pitch));
    }

    /** Fades out every sound of this Dweller (vanish, despawn, death). */
    public void stopAll() {
        active.clear();
        send(DwellerSoundPacket.stopAll(mob.getId()));
    }

    /** Like {@link #stopAll()} with an explicit (short) fade, used when the Berserker mode starts or ends. */
    public void stopAll(int fadeTicks) {
        active.clear();
        send(DwellerSoundPacket.stopAllFade(mob.getId(), fadeTicks));
    }

    // ---- Berserker voice -------------------------------------------------------------------------------------

    /** The activation scream (the provided clip, trimmed to exactly 1.5 s): one-shot, untouched by fades. */
    public void berserkScream() {
        send(DwellerSoundPacket.playEx(mob, SoundChannel.SCREAM, ModSounds.BERSERK_SCREAM.get(), 1.0F, 1.0F, 0, SoundFlags.NO_TAIL));
        LibrarySounds.transform(mob);   // library layer under the scream (the scream itself is untouched and plays in full)
    }

    /** The short roar of the Rage Roar move (separate file, never the intro). */
    public void berserkRoar() {
        send(DwellerSoundPacket.playEx(mob, SoundChannel.SCREAM, ModSounds.BERSERK_ROAR.get(), 1.0F, 1.0F, 2, SoundFlags.NO_TAIL));
        LibrarySounds.scream(mob);
    }

    /** Starts the gapless chase scream (engine loop). Does nothing if it is already running. */
    public void startRageLoop(float volume, float pitch, int fadeInTicks) {
        if (!com.wemmbudweller.config.WemmbuConfig.BERSERK_CHASE_SCREAM.get()) return;
        if (active.containsKey(SoundChannel.RAGE_LOOP)) return;
        Loop l = new Loop(ModSounds.BERSERK_LOOP.get(), volume, pitch, fadeInTicks, SoundFlags.ENGINE_LOOP | SoundFlags.NO_TAIL);
        active.put(SoundChannel.RAGE_LOOP, l);
        send(DwellerSoundPacket.playEx(mob, SoundChannel.RAGE_LOOP, l.event, volume, pitch, fadeInTicks, l.flags));
    }

    /** Fades the chase scream out (attacks, recovery, roar, stare, mode end). Does nothing if it is not running. */
    public void stopRageLoop(int fadeOutTicks) {
        if (active.remove(SoundChannel.RAGE_LOOP) == null) return;
        send(DwellerSoundPacket.stopFade(mob.getId(), SoundChannel.RAGE_LOOP, fadeOutTicks));
    }

    public boolean rageLoopRunning() { return active.containsKey(SoundChannel.RAGE_LOOP); }

    /** A player started tracking the entity: give it the loops that are already running. */
    public void resendTo(ServerPlayer p) {
        for (Map.Entry<SoundChannel, Loop> e : active.entrySet()) {
            Loop l = e.getValue();
            ModNetwork.sendTo(p, DwellerSoundPacket.playEx(mob, e.getKey(), l.event, l.volume, l.pitch, l.fade < 0 ? -1 : Math.min(l.fade, 3), l.flags));
        }
    }

    public void stopFor(ServerPlayer p) {
        ModNetwork.sendTo(p, DwellerSoundPacket.stopAll(mob.getId()));
    }
}
