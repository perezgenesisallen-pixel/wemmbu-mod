package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.wemmbudweller.client.ModModelLayers;
import com.wemmbudweller.client.model.WemmbuDwellerModel;
import com.wemmbudweller.entity.FalseWemmbuEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws the decoy as a flickering dark silhouette, and only for the player it was created for. */
public class FalseWemmbuRenderer extends EntityRenderer<FalseWemmbuEntity> {
    private final WemmbuDwellerModel<FalseWemmbuEntity> model;

    public FalseWemmbuRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new WemmbuDwellerModel<>(ctx.bakeLayer(ModModelLayers.DWELLER));
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(FalseWemmbuEntity e) {
        return WemmbuDwellerRenderer.TEXTURE;
    }

    @Override
    public void render(FalseWemmbuEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !e.isForPlayer(mc.player.getUUID())) return;

        float age = e.tickCount + pt;
        float fadeIn = Math.min(1.0F, age / 25.0F);
        float flicker = 0.62F + 0.18F * Mth.sin(age * 0.37F);
        if (((int) (age * 3.0F)) % 41 == 0) return; // dropped frame
        float alpha = fadeIn * flicker;

        float bodyYaw = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot);
        float headYaw = Mth.rotLerp(pt, e.yHeadRotO, e.yHeadRot);
        float pitch = Mth.lerp(pt, e.xRotO, e.getXRot());

        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        ps.scale(-1.0F, -1.0F, 1.0F);
        ps.translate(0.0F, -1.501F, 0.0F);
        model.setupAnim(e, 0.0F, 0.0F, age, headYaw - bodyYaw, pitch);

        VertexConsumer body = buf.getBuffer(RenderType.entityTranslucent(WemmbuDwellerRenderer.TEXTURE));
        model.renderToBuffer(ps, body, light, OverlayTexture.NO_OVERLAY, 0.12F, 0.12F, 0.16F, alpha);
        VertexConsumer glow = buf.getBuffer(RenderType.eyes(WemmbuDwellerRenderer.GLOW_TEXTURE));
        model.renderToBuffer(ps, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0.85F, 0.95F, 1.0F, alpha);
        ps.popPose();
    }
}
