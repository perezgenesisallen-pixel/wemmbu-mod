package com.wemmbudweller.network;

import com.wemmbudweller.client.sound.DwellerSoundManager;
import com.wemmbudweller.sound.SoundChannel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server to client: start a sound lane, fade one out, or fade out everything of one entity.
 * {@code fade} is the fade-in ticks of a PLAY or the fade-out ticks of a STOP (-1 = the client config default);
 * {@code flags}: {@link #F_NO_TAIL} (no tail fade at the end of the file: the file has its own fade baked in) and
 * {@link #F_ENGINE_LOOP} (gapless loop done by the sound engine itself).
 */
public record DwellerSoundPacket(byte action, int entityId, byte channel, ResourceLocation sound,
                                 float volume, float pitch, double x, double y, double z, int fade, byte flags) {
    public static final byte PLAY = 0, STOP = 1, STOP_ALL = 2;
    public static final byte F_NO_TAIL = (byte) com.wemmbudweller.sound.SoundFlags.NO_TAIL, F_ENGINE_LOOP = (byte) com.wemmbudweller.sound.SoundFlags.ENGINE_LOOP;
    private static final ResourceLocation NONE = new ResourceLocation("minecraft", "empty");

    public static DwellerSoundPacket play(Entity e, SoundChannel ch, SoundEvent ev, float vol, float pitch) {
        return playEx(e, ch, ev, vol, pitch, -1, (byte) 0);
    }

    public static DwellerSoundPacket playEx(Entity e, SoundChannel ch, SoundEvent ev, float vol, float pitch, int fadeIn, int flags) {
        return new DwellerSoundPacket(PLAY, e.getId(), (byte) ch.ordinal(), ev.getLocation(), vol, pitch, e.getX(), e.getY() + 1.5, e.getZ(), fadeIn, (byte) flags);
    }

    public static DwellerSoundPacket stop(int id, SoundChannel ch) { return stopFade(id, ch, -1); }

    public static DwellerSoundPacket stopFade(int id, SoundChannel ch, int fadeOut) {
        return new DwellerSoundPacket(STOP, id, (byte) ch.ordinal(), NONE, 0, 0, 0, 0, 0, fadeOut, (byte) 0);
    }

    public static DwellerSoundPacket stopAll(int id) { return stopAllFade(id, -1); }

    public static DwellerSoundPacket stopAllFade(int id, int fadeOut) {
        return new DwellerSoundPacket(STOP_ALL, id, (byte) 0, NONE, 0, 0, 0, 0, 0, fadeOut, (byte) 0);
    }

    public static void encode(DwellerSoundPacket p, FriendlyByteBuf b) {
        b.writeByte(p.action);
        b.writeInt(p.entityId);
        b.writeByte(p.channel);
        b.writeResourceLocation(p.sound);
        b.writeFloat(p.volume).writeFloat(p.pitch).writeDouble(p.x).writeDouble(p.y).writeDouble(p.z);
        b.writeInt(p.fade);
        b.writeByte(p.flags);
    }

    public static DwellerSoundPacket decode(FriendlyByteBuf b) {
        return new DwellerSoundPacket(b.readByte(), b.readInt(), b.readByte(), b.readResourceLocation(),
                b.readFloat(), b.readFloat(), b.readDouble(), b.readDouble(), b.readDouble(), b.readInt(), b.readByte());
    }

    public static void handle(DwellerSoundPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            SoundChannel ch = SoundChannel.byId(p.channel);
            switch (p.action) {
                case PLAY -> {
                    SoundEvent ev = BuiltInRegistries.SOUND_EVENT.get(p.sound);
                    if (ev != null) DwellerSoundManager.play(p.entityId, ch, ev, p.volume, p.pitch, p.x, p.y, p.z, p.fade, p.flags);
                }
                case STOP -> DwellerSoundManager.stop(p.entityId, ch, p.fade);
                default -> DwellerSoundManager.stopAll(p.entityId, p.fade);
            }
        }));
        ctx.get().setPacketHandled(true);
    }
}
