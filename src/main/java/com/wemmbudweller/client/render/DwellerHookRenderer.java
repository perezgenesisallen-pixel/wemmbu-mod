package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.wemmbudweller.client.ModModelLayers;
import com.wemmbudweller.client.model.RodMemory;
import com.wemmbudweller.client.model.SpearModels;
import com.wemmbudweller.entity.DwellerHookEntity;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.ability.RodController;
import com.wemmbudweller.entity.ability.RodPose;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws the hook (a 3D model whose eye faces the rod) and the fishing line from the rod tip to it. The line starts at the rod tip exactly as the
 * model drew it this frame ({@link RodMemory}); it sags while the line is slack and pulls straight when it is under load, with a faint shiver.
 */
public class DwellerHookRenderer extends EntityRenderer<DwellerHookEntity> {
    private static final int SEGMENTS = 20;
    private final SpearModels.Baked hook;

    public DwellerHookRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.hook = new SpearModels.Baked(ctx.bakeLayer(ModModelLayers.HOOK));
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(DwellerHookEntity e) { return DwellerRodLayer.TEX; }

    @Override
    public boolean shouldRender(DwellerHookEntity e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z) { return true; }

    @Override
    public void render(DwellerHookEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        Entity ow = e.level().getEntity(e.ownerId());
        Vec3 here = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
        float now = e.level().getGameTime() + pt;
        Vec3 tip = null;
        float tension = 0.4F;
        if (ow instanceof WemmbuDwellerEntity w) {
            float bodyYaw = Mth.rotLerp(pt, w.yBodyRotO, w.yBodyRot);
            Vec3 pos = new Vec3(Mth.lerp(pt, w.xo, w.getX()), Mth.lerp(pt, w.yo, w.getY()), Mth.lerp(pt, w.zo, w.getZ()));
            double[] drawn = RodMemory.freshTip(w, now);
            if (drawn != null) {
                tip = RodController.toWorld(pos, bodyYaw, drawn);
            } else {
                int phase = Math.max(RodPose.CAST, w.getRodPhase());
                tip = RodController.tipWorld(w, pos, bodyYaw, w.tickCount + pt, phase, Math.max(0.0F, now - w.getRodSince()));
            }
            int rp = w.getRodPhase();
            tension = switch (rp) {
                case RodPose.HOOKED, RodPose.REEL -> 1.0F;
                case RodPose.WAIT -> 0.55F;
                case RodPose.CAST -> 0.35F;
                default -> 0.12F;                       // failed cast / release: the line goes slack and is hauled in
            };
            if (e.state() == DwellerHookEntity.HOOKED) tension = Math.max(tension, 0.85F);
        }

        Vec3 toTip = tip == null ? new Vec3(0, 1, 0) : tip.subtract(here);
        double len = toTip.length();

        // ---------------------------------------------------------------- the hook, eye toward the rod
        ps.pushPose();
        ps.translate(0.0F, 0.0F, 0.0F);
        Vec3 d = len > 1.0E-4 ? toTip.scale(1.0 / len) : new Vec3(0, 1, 0);
        ps.scale(-1.0F, -1.0F, 1.0F);
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f((float) -d.x, (float) -d.y, (float) d.z)));
        float spin = e.state() == DwellerHookEntity.FLYING ? now * 22.0F : Mth.sin(now * 0.4F) * 6.0F;
        ps.mulPose(Axis.YP.rotationDegrees(spin));
        float pulse = 0.7F + 0.3F * Mth.sin(now * 0.5F);
        hook.render(ps, buf.getBuffer(RenderType.entityCutoutNoCull(DwellerRodLayer.TEX)), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        hook.render(ps, buf.getBuffer(RenderType.eyes(DwellerRodLayer.GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pulse, pulse, pulse, 1.0F);
        ps.popPose();

        if (tip == null || len < 0.05) return;

        // ---------------------------------------------------------------- the line
        VertexConsumer vc = buf.getBuffer(RenderType.lineStrip());
        PoseStack.Pose pose = ps.last();
        // the line leaves the hook eye (a little toward the rod) and ends at the rod tip
        Vec3 start = d.scale(0.30);
        Vec3 end = toTip;
        double span = end.subtract(start).length();
        double sag = (1.0 - tension) * Math.min(1.6, span * 0.30);
        float shiver = tension > 0.9F ? 0.012F * Mth.sin(now * 2.3F) : 0.0F;
        float r = Mth.lerp(tension, 0.86F, 0.95F), g = Mth.lerp(tension, 0.85F, 0.66F), b = Mth.lerp(tension, 0.80F, 0.62F);
        Vec3[] pts = new Vec3[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            float u = (float) i / SEGMENTS;
            Vec3 p = start.add(end.subtract(start).scale(u));
            double hang = sag * 4.0 * u * (1.0 - u);
            double wob = shiver * Mth.sin(u * 9.0F + now * 1.7F) * Mth.sin(u * Mth.PI) * span;
            pts[i] = p.add(wob, -hang + wob * 0.5, -wob);
        }
        for (int i = 0; i <= SEGMENTS; i++) {
            Vec3 a = pts[i], n = i < SEGMENTS ? pts[i + 1].subtract(a) : a.subtract(pts[i - 1]);
            double nl = Math.max(1.0E-5, n.length());
            vc.vertex(pose.pose(), (float) a.x, (float) a.y, (float) a.z).color(r, g, b, 1.0F)
                    .normal(pose.normal(), (float) (n.x / nl), (float) (n.y / nl), (float) (n.z / nl)).endVertex();
        }
    }
}
