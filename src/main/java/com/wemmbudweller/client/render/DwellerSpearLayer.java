package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wemmbudweller.client.ModModelLayers;
import com.wemmbudweller.client.model.SpearModels;
import com.wemmbudweller.client.model.WemmbuDwellerModel;
import com.wemmbudweller.entity.DwellerAnimatable;
import com.wemmbudweller.entity.ability.Weapon;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * Draws the Diamond / Netherite spear in the hand: the spear model is rendered inside the pose of the
 * {@code weapon_hand} bone (the same bone the flail hangs from), so it follows the hand through every animation.
 * Hidden while the spear is thrown, shrunk/grown during the flail <-> spear switch.
 */
public class DwellerSpearLayer<T extends Mob & DwellerAnimatable> extends RenderLayer<T, WemmbuDwellerModel<T>> {
    private final SpearModels.Baked diamond, netherite;

    public DwellerSpearLayer(RenderLayerParent<T, WemmbuDwellerModel<T>> parent, EntityModelSet models) {
        super(parent);
        this.diamond = new SpearModels.Baked(models.bakeLayer(ModModelLayers.SPEAR_DIAMOND));
        this.netherite = new SpearModels.Baked(models.bakeLayer(ModModelLayers.SPEAR_NETHERITE));
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, T e, float limbSwing, float limbSwingAmount,
                       float partial, float age, float netYaw, float pitch) {
        int w = e.getWeapon();
        if (w == Weapon.FLAIL || w == Weapon.ROD || e.isInvisible() || e.getSpearAway() == 1 || e.getSpearAway() == 2) return;
        float s = WemmbuDwellerModel.weaponScale(e, partial);
        if (s <= 0.01F) return;
        boolean net = w == Weapon.NETHERITE;
        SpearModels.Baked model = net ? netherite : diamond;
        int overlay = LivingEntityRenderer.getOverlayCoords(e, 0.0F);

        ps.pushPose();
        getParentModel().translateToWeaponHand(ps);
        ps.scale(s, s, s);
        model.render(ps, buf.getBuffer(RenderType.entityCutoutNoCull(net ? DwellerSpearRenderer.NETHERITE : DwellerSpearRenderer.DIAMOND)), light, overlay, 1, 1, 1, 1);
        float pulse = 0.7F + 0.3F * Mth.sin(age * (e.isFrenzy() ? 0.9F : 0.3F));
        model.render(ps, buf.getBuffer(RenderType.eyes(net ? DwellerSpearRenderer.NETHERITE_GLOW : DwellerSpearRenderer.DIAMOND_GLOW)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pulse, pulse, pulse, 1.0F);
        ps.popPose();
    }
}
