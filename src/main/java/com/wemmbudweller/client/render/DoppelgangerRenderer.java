package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wemmbudweller.entity.DoppelgangerEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Draws the doppelganger with its target's skin, and only for that player. */
public class DoppelgangerRenderer extends MobRenderer<DoppelgangerEntity, PlayerModel<DoppelgangerEntity>> {
    public DoppelgangerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(DoppelgangerEntity e) {
        UUID id = e.getTargetUUID();
        Minecraft mc = Minecraft.getInstance();
        if (id != null && mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(id);
            if (info != null) return info.getSkinLocation();
        }
        return DefaultPlayerSkin.getDefaultSkin(id != null ? id : new UUID(0L, 0L));
    }

    @Override
    public void render(DoppelgangerEntity e, float yaw, float partialTick, PoseStack ps, MultiBufferSource buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !e.isForPlayer(mc.player.getUUID())) return;
        super.render(e, yaw, partialTick, ps, buf, light);
    }

    @Override
    protected boolean shouldShowName(DoppelgangerEntity e) { return false; }
}
