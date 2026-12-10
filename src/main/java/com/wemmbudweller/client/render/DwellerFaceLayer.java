package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.client.face.FaceCache;
import com.wemmbudweller.client.face.FaceGeometry;
import com.wemmbudweller.client.face.FaceMotion;
import com.wemmbudweller.client.model.WemmbuDwellerModel;
import com.wemmbudweller.entity.DwellerAnimatable;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Draws the animated face (eye sockets, pupils, lids, brows, the grin, cracks, glitches) as flat quads just in front of the
 * head's front face. The geometry comes from {@link FaceGeometry}; the expression from {@link FaceMotion}.
 * The reference skin underneath is never replaced, so the face stays recognisably Wemmbu.
 *
 * Draw order: displaced skin rows (rare texture glitches), then the dark shapes (both lit, alpha blended, no depth writes so
 * they cannot fight each other), then the additive full-bright eyes.
 */
public class DwellerFaceLayer<T extends Mob & DwellerAnimatable> extends RenderLayer<T, WemmbuDwellerModel<T>> {
    public static final ResourceLocation FACE_TEXTURE = new ResourceLocation(WemmbuDwellerMod.MODID, "textures/entity/wemmbu_dweller_face.png");
    /** Model pixels in front of the head's front face (z = -4). Large enough to never z-fight with the skin up to the draw distance. */
    private static final float Z_OVERLAY = -4.15F, Z_GLOW = -4.22F;
    private static final double MAX_DISTANCE_SQR = 48.0 * 48.0;

    private final FaceGeometry geo = new FaceGeometry();

    public DwellerFaceLayer(RenderLayerParent<T, WemmbuDwellerModel<T>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, T e, float limbSwing, float limbSwingAmount,
                       float partial, float age, float netYaw, float pitch) {
        if (!e.hasFaceSystem() || e.isInvisible()) return;
        Entity cam = Minecraft.getInstance().getCameraEntity();
        if (cam != null && cam.distanceToSqr(e) > MAX_DISTANCE_SQR) return;       // too far to see a face
        FaceMotion.Face face = FaceCache.current(e);
        if (face == null) return;
        boolean cloaked = e instanceof WemmbuDwellerEntity w && w.isCloaked();
        geo.build(face, FaceCache.nowOf(e), e.getId(), cloaked);
        if (geo.n == 0) return;

        int overlay = LivingEntityRenderer.getOverlayCoords(e, 0.0F);              // flashes red with the body when he is hurt
        boolean strips = false, darks = false, glows = false;
        for (int i = 0; i < geo.n; i++) {
            switch (geo.kind[i]) {
                case FaceGeometry.STRIP -> strips = true;
                case FaceGeometry.DARK -> darks = true;
                default -> glows = true;
            }
        }

        ps.pushPose();
        getParentModel().translateToHead(ps);
        PoseStack.Pose pose = ps.last();
        if (!cloaked) {
            if (strips) draw(buf.getBuffer(FaceRenderTypes.overlay(WemmbuDwellerRenderer.TEXTURE)), pose, FaceGeometry.STRIP, Z_OVERLAY, light, overlay);
            if (darks) draw(buf.getBuffer(FaceRenderTypes.overlay(FACE_TEXTURE)), pose, FaceGeometry.DARK, Z_OVERLAY, light, overlay);
        }
        if (glows) draw(buf.getBuffer(RenderType.eyes(FACE_TEXTURE)), pose, FaceGeometry.GLOW, Z_GLOW, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }

    private void draw(VertexConsumer vc, PoseStack.Pose pose, int kind, float z, int light, int overlay) {
        Matrix4f m = pose.pose();
        Matrix3f nrm = pose.normal();
        boolean strip = kind == FaceGeometry.STRIP;
        for (int i = 0; i < geo.n; i++) {
            if (geo.kind[i] != kind) continue;
            // flat colour quads sample the middle of the white texture
            float ua = strip ? geo.u0[i] : 0.5F, va = strip ? geo.v0[i] : 0.5F;
            float ub = strip ? geo.u1[i] : 0.5F, vb = strip ? geo.v1[i] : 0.5F;
            quad(vc, m, nrm, geo.x0[i], geo.y0[i], geo.x1[i], geo.y1[i], z, geo.cr[i], geo.cg[i], geo.cb[i], geo.ca[i], ua, va, ub, vb, light, overlay);
        }
    }

    /**
     * One flat quad on the front of the head (-z), in model pixels. The vertex order is the one vanilla uses for the north face of a
     * model box, so it is front-facing for the culled additive eye type as well; the translucent overlay type does not cull.
     */
    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, float x0, float y0, float x1, float y1, float z,
                             float r, float g, float b, float a, float u0, float v0, float u1, float v1, int light, int overlay) {
        float s = 1.0F / 16.0F;
        vertex(vc, m, n, x1 * s, y0 * s, z * s, r, g, b, a, u1, v0, light, overlay);   // right, top
        vertex(vc, m, n, x0 * s, y0 * s, z * s, r, g, b, a, u0, v0, light, overlay);   // left, top
        vertex(vc, m, n, x0 * s, y1 * s, z * s, r, g, b, a, u0, v1, light, overlay);   // left, bottom
        vertex(vc, m, n, x1 * s, y1 * s, z * s, r, g, b, a, u1, v1, light, overlay);   // right, bottom
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z,
                               float r, float g, float b, float a, float u, float v, int light, int overlay) {
        vc.vertex(m, x, y, z).color(r, g, b, a).uv(u, v).overlayCoords(overlay).uv2(light).normal(n, 0.0F, 0.0F, -1.0F).endVertex();
    }
}
