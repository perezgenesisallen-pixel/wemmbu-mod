package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.client.ModModelLayers;
import com.wemmbudweller.client.model.SpearModels;
import com.wemmbudweller.entity.DwellerSpearEntity;
import com.wemmbudweller.entity.ability.Weapon;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the thrown spear with the same 3D models the Dweller holds, pointing along its flight direction. */
public class DwellerSpearRenderer extends EntityRenderer<DwellerSpearEntity> {
    public static final ResourceLocation DIAMOND = tex("spear_diamond"), DIAMOND_GLOW = tex("spear_diamond_glow"),
            NETHERITE = tex("spear_netherite"), NETHERITE_GLOW = tex("spear_netherite_glow");

    private static ResourceLocation tex(String n) { return new ResourceLocation(WemmbuDwellerMod.MODID, "textures/entity/" + n + ".png"); }

    private final SpearModels.Baked diamond, netherite;

    public DwellerSpearRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.diamond = new SpearModels.Baked(ctx.bakeLayer(ModModelLayers.SPEAR_DIAMOND));
        this.netherite = new SpearModels.Baked(ctx.bakeLayer(ModModelLayers.SPEAR_NETHERITE));
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(DwellerSpearEntity e) {
        return e.weapon() == Weapon.NETHERITE ? NETHERITE : DIAMOND;
    }

    @Override
    public void render(DwellerSpearEntity e, float yawIgnored, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        boolean net = e.weapon() == Weapon.NETHERITE;
        SpearModels.Baked model = net ? netherite : diamond;
        float yaw = Mth.rotLerp(pt, e.yRotO, e.getYRot()) * Mth.DEG_TO_RAD;
        float pitch = Mth.lerp(pt, e.xRotO, e.getXRot()) * Mth.DEG_TO_RAD;
        // world direction of the flight (Minecraft's yaw/pitch convention)
        float dx = -Mth.sin(yaw) * Mth.cos(pitch), dy = -Mth.sin(pitch), dz = Mth.cos(yaw) * Mth.cos(pitch);
        float age = e.tickCount + pt;

        ps.pushPose();
        // the models are authored for entity space (scale -1,-1,1 like every LivingEntityRenderer), with the tip along +y
        ps.scale(-1.0F, -1.0F, 1.0F);
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(-dx, -dy, dz)));
        if (e.phase() != DwellerSpearEntity.STUCK) ps.mulPose(Axis.YP.rotationDegrees(age * 38.0F));   // spins while it flies / returns
        model.render(ps, buf.getBuffer(RenderType.entityCutoutNoCull(net ? NETHERITE : DIAMOND)), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        float pulse = 0.75F + 0.25F * Mth.sin(age * 0.5F);
        model.render(ps, buf.getBuffer(RenderType.eyes(net ? NETHERITE_GLOW : DIAMOND_GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pulse, pulse, pulse, 1);
        ps.popPose();
    }
}
