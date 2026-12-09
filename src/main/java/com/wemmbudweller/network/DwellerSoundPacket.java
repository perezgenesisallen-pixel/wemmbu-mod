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

/** Server to client: start a sound lane, fade one out, or fade out everything of one entity. */
public record DwellerSoundPacket(byte action, int entityId, byte channel, ResourceLocation sound,
                                 float volume, float pitch, double x, double y, double z) {
    public static final byte PLAY = 0, STOP = 1, STOP_ALL = 2;
    private static final ResourceLocation NONE = new ResourceLocation("minecraft", "empty");

    public static DwellerSoundPacket play(Entity e, SoundChannel ch, SoundEvent ev, float vol, float pitch) {
        return new DwellerSoundPacket(PLAY, e.getId(), (byte) ch.ordinal(), ev.getLocation(), vol, pitch, e.getX(), e.getY() + 1.5, e.getZ());
    }

    public static DwellerSoundPacket stop(int id, SoundChannel ch) {
        return new DwellerSoundPacket(STOP, id, (byte) ch.ordinal(), NONE, 0, 0, 0, 0, 0);
    }

    public static DwellerSoundPacket stopAll(int id) {
        return new DwellerSoundPacket(STOP_ALL, id, (byte) 0, NONE, 0, 0, 0, 0, 0);
    }

    public static void encode(DwellerSoundPacket p, FriendlyByteBuf b) {
        b.writeByte(p.action);
        b.writeInt(p.entityId);
        b.writeByte(p.channel);
        b.writeResourceLocation(p.sound);
        b.writeFloat(p.volume).writeFloat(p.pitch).writeDouble(p.x).writeDouble(p.y).writeDouble(p.z);
    }

    public static DwellerSoundPacket decode(FriendlyByteBuf b) {
        return new DwellerSoundPacket(b.readByte(), b.readInt(), b.readByte(), b.readResourceLocation(),
                b.readFloat(), b.readFloat(), b.readDouble(), b.readDouble(), b.readDouble());
    }

    public static void handle(DwellerSoundPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            SoundChannel ch = SoundChannel.byId(p.channel);
            switch (p.action) {
                case PLAY -> {
                    SoundEvent ev = BuiltInRegistries.SOUND_EVENT.get(p.sound);
                    if (ev != null) DwellerSoundManager.play(p.entityId, ch, ev, p.volume, p.pitch, p.x, p.y, p.z);
                }
                case STOP -> DwellerSoundManager.stop(p.entityId, ch, false);
                default -> DwellerSoundManager.stopAll(p.entityId, false);
            }
        }));
        ctx.get().setPacketHandled(true);
    }
}
