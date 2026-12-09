package com.wemmbudweller.network;

import com.wemmbudweller.client.ClientDreadState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server to client: how strongly this player should feel the Dweller's presence (0..1). */
public record DreadPacket(float intensity, boolean hunting) {
    public static void encode(DreadPacket p, FriendlyByteBuf buf) {
        buf.writeFloat(p.intensity);
        buf.writeBoolean(p.hunting);
    }

    public static DreadPacket decode(FriendlyByteBuf buf) {
        return new DreadPacket(buf.readFloat(), buf.readBoolean());
    }

    public static void handle(DreadPacket p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientDreadState.onDread(p.intensity, p.hunting));
    }
}
