package com.wemmbudweller.network;

import com.wemmbudweller.WemmbuDwellerMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    private static final String PROTOCOL = "4";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(WemmbuDwellerMod.MODID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private ModNetwork() {}

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(DreadPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DreadPacket::encode).decoder(DreadPacket::decode).consumerMainThread(DreadPacket::handle).add();
        CHANNEL.messageBuilder(GlitchPulsePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GlitchPulsePacket::encode).decoder(GlitchPulsePacket::decode).consumerMainThread(GlitchPulsePacket::handle).add();
        CHANNEL.messageBuilder(DwellerSoundPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DwellerSoundPacket::encode).decoder(DwellerSoundPacket::decode).consumerMainThread(DwellerSoundPacket::handle).add();
        CHANNEL.messageBuilder(HookFeedbackPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(HookFeedbackPacket::encode).decoder(HookFeedbackPacket::decode).consumerMainThread(HookFeedbackPacket::handle).add();
    }

    public static void sendTo(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }
}
