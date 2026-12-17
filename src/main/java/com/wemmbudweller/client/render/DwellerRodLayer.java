package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.client.ModModelLayers;
import com.wemmbudweller.client.model.RodModels;
import com.wemmbudweller.client.model.SpearModels;
import com.wemmbudweller.client.model.WemmbuDwellerModel;
import com.wemmbudweller.entity.DwellerAnimatable;
import com.wemmbudweller.entity.ability.RodPose;
import com.wemmbudweller.entity.ability.Weapon;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * Draws the 3D fishing rod in his hand (inside the pose of the {@code weapon_hand} bone, like the spears). While the hook is still on the
 * rod (equipping, winding up the cast, putting it away) the hook is drawn tied to the tip, pointing along the rod.
 */
public class DwellerRodLayer<T extends Mob & DwellerAnimatable> extends RenderLayer<T, WemmbuDwellerModel<T>> {
    public static final ResourceLocation TEX = new ResourceLocation(WemmbuDwellerMod.MODID, "textures/entity/rod.png");
    public static final ResourceLocation GLOW = new ResourceLocation(WemmbuDwellerMod.MODID, "textures/entity/rod_glow.png");

    private final SpearModels.Baked rod, hook;

    public DwellerRodLayer(RenderLayerParent<T, WemmbuDwellerModel<T>> parent, EntityModelSet models) {
        super(parent);
        this.rod = new SpearModels.Baked(models.bakeLayer(ModModelLayers.ROD));
        this.hook = new SpearModels.Baked(models.bakeLayer(ModModelLayers.HOOK));
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, T e, float limbSwing, float limbSwingAmount,
                       float partial, float age, float netYaw, float pitch) {
        if (e.getWeapon() != Weapon.ROD || e.isInvisible()) return;
        float s = WemmbuDwellerModel.weaponScale(e, partial);
        if (s <= 0.01F) return;
        int phase = e.getRodPhase();
        float t = e.level().getGameTime() + partial - e.getRodSince();
        boolean hookOnRod = phase == RodPose.EQUIP || phase == RodPose.UNEQUIP || phase == RodPose.NONE || (phase == RodPose.CAST && t < RodPose.CAST_RELEASE);
        int overlay = LivingEntityRenderer.getOverlayCoords(e, 0.0F);
        float pulse = 0.7F + 0.3F * Mth.sin(age * 0.25F);

        ps.pushPose();
        getParentModel().translateToWeaponHand(ps);
        ps.scale(s, s, s);
        rod.render(ps, buf.getBuffer(RenderType.entityCutoutNoCull(TEX)), light, overlay, 1, 1, 1, 1);
        rod.render(ps, buf.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pulse, pulse, pulse, 1.0F);
        if (hookOnRod) {
            ps.pushPose();
            ps.translate(0.0F, (float) (RodPose.TIP + 6.0) / 16.0F, 0.0F);       // tied on, the shank pointing out along the rod
            ps.mulPose(Axis.XP.rotationDegrees(180.0F));
            hook.render(ps, buf.getBuffer(RenderType.entityCutoutNoCull(TEX)), light, overlay, 1, 1, 1, 1);
            hook.render(ps, buf.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pulse, pulse, pulse, 1.0F);
            ps.popPose();
        }
        ps.popPose();
    }
}
