package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.client.ModModelLayers;
import com.wemmbudweller.client.model.WemmbuDwellerModel;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class WemmbuDwellerRenderer extends MobRenderer<WemmbuDwellerEntity, WemmbuDwellerModel<WemmbuDwellerEntity>> {
    public static final ResourceLocation TEXTURE = new ResourceLocation(WemmbuDwellerMod.MODID, "textures/entity/wemmbu_dweller.png");
    public static final ResourceLocation GLOW_TEXTURE = new ResourceLocation(WemmbuDwellerMod.MODID, "textures/entity/wemmbu_dweller_glow.png");

    public WemmbuDwellerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new WemmbuDwellerModel<>(ctx.bakeLayer(ModModelLayers.DWELLER)), 0.6F);
        this.addLayer(new DwellerGlowLayer<>(this));
        this.addLayer(new DwellerFaceLayer<>(this));
        this.addLayer(new DwellerSpearLayer<>(this, ctx.getModelSet()));
        this.addLayer(new DwellerRodLayer<>(this, ctx.getModelSet()));
        this.addLayer(new GlitchGhostLayer<>(this));
    }

    @Override
    public ResourceLocation getTextureLocation(WemmbuDwellerEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(WemmbuDwellerEntity e, float yaw, float partialTick, PoseStack ps, MultiBufferSource buf, int light) {
        if (e.isVanished()) return;
        super.render(e, yaw, partialTick, ps, buf, light);
    }

    /** Cloaked (Invisible Knight): the body is drawn ~85% transparent while the eyes keep glowing. */
    @Override
    protected boolean isBodyVisible(WemmbuDwellerEntity e) {
        return !e.isCloaked() && super.isBodyVisible(e);
    }

    @Override
    protected void scale(WemmbuDwellerEntity e, PoseStack ps, float partialTick) {
        if (e.getGlitchTicks() > 0) {
            float age = e.tickCount + partialTick;
            ps.scale(1.0F + 0.10F * Mth.sin(age * 3.1F), 1.0F - 0.04F * Mth.sin(age * 2.3F), 1.0F);
        }
    }

    @Override
    protected boolean shouldShowName(WemmbuDwellerEntity e) {
        return false;
    }
}
