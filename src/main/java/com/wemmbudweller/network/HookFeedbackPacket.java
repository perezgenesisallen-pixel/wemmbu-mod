package com.wemmbudweller.network;

import com.wemmbudweller.client.fx.HookFeedback;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server to the hooked player only: the line went taut (START), a reel stroke tugs (TUG), the line is gone (END). Drives the subtle screen feedback. */
public record HookFeedbackPacket(int mode, float strength) {
    public static final int START = 0, TUG = 1, END = 2;

    public static void encode(HookFeedbackPacket p, FriendlyByteBuf buf) {
        buf.writeByte(p.mode);
        buf.writeFloat(p.strength);
    }

    public static HookFeedbackPacket decode(FriendlyByteBuf buf) { return new HookFeedbackPacket(buf.readByte(), buf.readFloat()); }

    public static void handle(HookFeedbackPacket p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> HookFeedback.onPacket(p.mode, p.strength));
    }
}
