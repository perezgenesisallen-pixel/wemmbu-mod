package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wemmbudweller.client.model.WemmbuDwellerModel;
import com.wemmbudweller.entity.DwellerAnimatable;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Mob;

/** RGB-split "ghost" copies of the body, drawn during glitch bursts (and rarely while hunting). */
public class GlitchGhostLayer<T extends Mob & DwellerAnimatable> extends RenderLayer<T, WemmbuDwellerModel<T>> {
    public GlitchGhostLayer(RenderLayerParent<T, WemmbuDwellerModel<T>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, T e, float limbSwing, float limbSwingAmount,
                       float partial, float age, float netYaw, float pitch) {
        if (e.isInvisible()) return;
        int gl = e.getGlitchTicks();
        boolean burst = gl > 0 || (e.isHuntingMode() && ((int) age % 23) < 2);
        if (!burst) return;
        float off = 0.05F + 0.02F * Math.min(Math.max(gl, 1), 6);
        VertexConsumer vc = buf.getBuffer(RenderType.eyes(WemmbuDwellerRenderer.TEXTURE));
        ps.pushPose();
        ps.translate(off, 0.0F, 0.0F);
        getParentModel().renderToBuffer(ps, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 0.1F, 0.25F, 0.55F);
        ps.popPose();
        ps.pushPose();
        ps.translate(-off, 0.0F, 0.0F);
        getParentModel().renderToBuffer(ps, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0.1F, 0.9F, 1.0F, 0.5F);
        ps.popPose();
    }
}
