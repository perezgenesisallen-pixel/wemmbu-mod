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
    private record Loop(SoundEvent event, float volume, float pitch) {}

    private final WemmbuDwellerEntity mob;
    private final Map<SoundChannel, Loop> active = new EnumMap<>(SoundChannel.class);

    public DwellerAudio(WemmbuDwellerEntity mob) { this.mob = mob; }

    private void send(DwellerSoundPacket p) {
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> mob), p);
    }

    /** Re-evaluates the looping lanes (call every tick; it only acts every 10 ticks). */
    public void tick(DwellerState state, boolean hunting, boolean attacking) {
        if (mob.tickCount % 10 != 0) return;
        Map<SoundChannel, Loop> want = new EnumMap<>(SoundChannel.class);
        if (!mob.isVanished() && mob.isAlive()) {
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
        }
        for (SoundChannel ch : SoundChannel.values()) {
            if (!ch.loop) continue;
            Loop have = active.get(ch), need = want.get(ch);
            if (have != null && need == null) {
                send(DwellerSoundPacket.stop(mob.getId(), ch));
                active.remove(ch);
            } else if (need != null && (have == null || have.event != need.event)) {
                send(DwellerSoundPacket.play(mob, ch, need.event, need.volume, need.pitch));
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

    /** A player started tracking the entity: give it the loops that are already running. */
    public void resendTo(ServerPlayer p) {
        for (Map.Entry<SoundChannel, Loop> e : active.entrySet()) {
            Loop l = e.getValue();
            ModNetwork.sendTo(p, DwellerSoundPacket.play(mob, e.getKey(), l.event, l.volume, l.pitch));
        }
    }

    public void stopFor(ServerPlayer p) {
        ModNetwork.sendTo(p, DwellerSoundPacket.stopAll(mob.getId()));
    }
}
