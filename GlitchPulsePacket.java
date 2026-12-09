package com.wemmbudweller.network;

import com.wemmbudweller.client.ClientDreadState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server to client: a short burst of screen glitching. */
public record GlitchPulsePacket(int ticks, float strength) {
    public static void encode(GlitchPulsePacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.ticks);
        buf.writeFloat(p.strength);
    }

    public static GlitchPulsePacket decode(FriendlyByteBuf buf) {
        return new GlitchPulsePacket(buf.readVarInt(), buf.readFloat());
    }

    public static void handle(GlitchPulsePacket p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientDreadState.onPulse(p.ticks, p.strength));
    }
}
