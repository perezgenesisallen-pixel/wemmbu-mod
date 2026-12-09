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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/** Emissive eyes, mouth and flail cracks. Turns red and unstable while hunting. */
public class DwellerGlowLayer<T extends Mob & DwellerAnimatable> extends RenderLayer<T, WemmbuDwellerModel<T>> {
    public DwellerGlowLayer(RenderLayerParent<T, WemmbuDwellerModel<T>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, T e, float limbSwing, float limbSwingAmount,
                       float partial, float age, float netYaw, float pitch) {
        if (e.isInvisible()) return;
        if (e.getGlitchTicks() > 0 && ((int) age % 4) < 2) return; // eyes flicker out during glitches
        float r = 0.85F, g = 0.95F, b = 1.0F;
        if (e.isHuntingMode()) {
            float f = 0.75F + 0.25F * Mth.sin(age * 0.7F);
            r = 1.0F * f; g = 0.12F * f; b = 0.3F * f;
        }
        VertexConsumer vc = buf.getBuffer(RenderType.eyes(WemmbuDwellerRenderer.GLOW_TEXTURE));
        getParentModel().renderToBuffer(ps, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, r, g, b, 1.0F);
    }
}
