package com.wemmbudweller.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * The two custom 3D spears. Both are built from real cubes in the weapon bone's frame: the shaft runs along +y
 * through the origin (the point inside the fist), the tip is at +y (diamond 41 px, netherite 48 px, see
 * {@link com.wemmbudweller.entity.ability.SpearPose}) and the butt at -y. UV layout: 64x64 material atlas painted by
 * tools/generate_spears.py (SHAFT, CRYSTAL, TRIM, DARK, ACCENT regions).
 *
 * Every piece is declared with {@code part(...)}: name, material, pivot offset, rotation (radians, ZYX like vanilla),
 * then the box (x, y, z, w, h, d). tools/spear_preview/preview.py parses these lines to draw an offline preview.
 */
public final class SpearModels {
    private SpearModels() {}

    // material atlas origins (u, v) in the 64x64 texture
    private static final int[] M_SHAFT = {0, 0}, M_CRYSTAL = {12, 0}, M_TRIM = {44, 0}, M_DARK = {12, 24}, M_ACCENT = {44, 24};

    private static void part(PartDefinition root, String name, int[] mat, float ox, float oy, float oz, float rx, float ry, float rz,
                             float x, float y, float z, float w, float h, float d) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(mat[0], mat[1]).addBox(x, y, z, w, h, d),
                PartPose.offsetAndRotation(ox, oy, oz, rx, ry, rz));
    }

    // ------------------------------------------------------------------------------------------------ diamond
    public static LayerDefinition diamond() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        // pole, butt and grip wraps
        part(r, "shaft", M_SHAFT, 0, 0, 0, 0, 0, 0, -1.0F, -10.0F, -1.0F, 2, 33, 2);
        part(r, "butt_cap", M_TRIM, 0, 0, 0, 0, 0, 0, -1.6F, -11.0F, -1.6F, 3.2F, 2, 3.2F);
        part(r, "butt_spike", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -0.6F, -12.0F, -0.6F, 1.2F, 1.5F, 1.2F);
        part(r, "wrap_1", M_TRIM, 0, 0, 0, 0, 0, 0, -1.3F, 0.0F, -1.3F, 2.6F, 1.2F, 2.6F);
        part(r, "wrap_2", M_TRIM, 0, 0, 0, 0, 0, 0, -1.3F, 2.8F, -1.3F, 2.6F, 1.2F, 2.6F);
        part(r, "wrap_3", M_TRIM, 0, 0, 0, 0, 0, 0, -1.3F, 5.6F, -1.3F, 2.6F, 1.2F, 2.6F);
        // collar
        part(r, "collar_low", M_TRIM, 0, 0, 0, 0, 0, 0, -1.9F, 22.0F, -1.9F, 3.8F, 2, 3.8F);
        part(r, "collar_up", M_TRIM, 0, 0, 0, 0, 0, 0, -1.3F, 24.0F, -1.3F, 2.6F, 2, 2.6F);
        // stepped, leaf-shaped crystal head
        part(r, "head_1", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -2.5F, 26.0F, -0.9F, 5, 3, 1.8F);
        part(r, "head_2", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -3.0F, 29.0F, -0.9F, 6, 4, 1.8F);
        part(r, "head_3", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -2.2F, 33.0F, -0.8F, 4.4F, 3, 1.6F);
        part(r, "head_4", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -1.4F, 36.0F, -0.7F, 2.8F, 3, 1.4F);
        part(r, "head_tip", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -0.6F, 39.0F, -0.5F, 1.2F, 2, 1);
        // dark corrupted core running through the blade (cross section makes the head truly 3D)
        part(r, "core", M_DARK, 0, 0, 0, 0, 0, 0, -0.5F, 27.0F, -1.3F, 1, 12, 2.6F);
        part(r, "core_gem", M_ACCENT, 0, 0, 0, 0, 0, 0, -0.8F, 25.4F, -1.4F, 1.6F, 1.6F, 2.8F);
        // barbs at the base of the blade
        part(r, "barb_l", M_CRYSTAL, 3.0F, 28.0F, 0, 0, 0, -0.75F, 0.0F, -0.6F, -0.6F, 1.6F, 4.5F, 1.2F);
        part(r, "barb_r", M_CRYSTAL, -3.0F, 28.0F, 0, 0, 0, 0.75F, -1.6F, -0.6F, -0.6F, 1.6F, 4.5F, 1.2F);
        // the supernatural corruption: a crooked secondary crystal and a drifting shard
        part(r, "crooked_shard", M_DARK, 1.6F, 31.0F, 0, 0.2F, 0.4F, -0.5F, -0.7F, 0.0F, -0.7F, 1.4F, 7, 1.4F);
        part(r, "drift_shard", M_ACCENT, -3.6F, 35.0F, 0.9F, 0.4F, 0.2F, 0.5F, -0.5F, 0.0F, -0.5F, 1, 3.2F, 1);
        part(r, "low_shard", M_CRYSTAL, 1.0F, 16.0F, 0.6F, 0.3F, 0.0F, -0.35F, -0.5F, 0.0F, -0.5F, 1, 4, 1);
        return LayerDefinition.create(mesh, 64, 64);
    }

    // ------------------------------------------------------------------------------------------------ netherite
    public static LayerDefinition netherite() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        part(r, "shaft", M_SHAFT, 0, 0, 0, 0, 0, 0, -1.0F, -11.0F, -1.0F, 2, 38, 2);
        part(r, "pommel", M_TRIM, 0, 0, 0, 0, 0, 0, -2.0F, -12.0F, -2.0F, 4, 2.5F, 4);
        part(r, "pommel_spike", M_DARK, 0, 0, 0, 0, 0, 0, -0.7F, -14.0F, -0.7F, 1.4F, 2.2F, 1.4F);
        part(r, "wrap_1", M_TRIM, 0, 0, 0, 0, 0, 0, -1.4F, -0.2F, -1.4F, 2.8F, 1.3F, 2.8F);
        part(r, "wrap_2", M_TRIM, 0, 0, 0, 0, 0, 0, -1.4F, 2.6F, -1.4F, 2.8F, 1.3F, 2.8F);
        part(r, "wrap_3", M_TRIM, 0, 0, 0, 0, 0, 0, -1.4F, 5.4F, -1.4F, 2.8F, 1.3F, 2.8F);
        part(r, "wrap_4", M_TRIM, 0, 0, 0, 0, 0, 0, -1.4F, 8.2F, -1.4F, 2.8F, 1.3F, 2.8F);
        // spiked collar with a glowing purple gem
        part(r, "collar", M_TRIM, 0, 0, 0, 0, 0, 0, -2.3F, 25.0F, -2.3F, 4.6F, 2.6F, 4.6F);
        part(r, "spike_l", M_DARK, 0, 0, 0, 0, 0, 0, 2.2F, 25.7F, -0.5F, 2.2F, 1, 1);
        part(r, "spike_r", M_DARK, 0, 0, 0, 0, 0, 0, -4.4F, 25.7F, -0.5F, 2.2F, 1, 1);
        part(r, "spike_f", M_DARK, 0, 0, 0, 0, 0, 0, -0.5F, 25.7F, -4.4F, 1, 1, 2.2F);
        part(r, "spike_b", M_DARK, 0, 0, 0, 0, 0, 0, -0.5F, 25.7F, 2.2F, 1, 1, 2.2F);
        part(r, "gem", M_ACCENT, 0, 0, 0, 0, 0, 0, -1.1F, 27.4F, -1.1F, 2.2F, 2.2F, 2.2F);
        // long serrated blade
        part(r, "head_1", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -3.0F, 29.6F, -1.0F, 6, 3.4F, 2);
        part(r, "head_2", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -3.8F, 33.0F, -1.0F, 7.6F, 5, 2);
        part(r, "head_3", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -2.6F, 38.0F, -0.9F, 5.2F, 5, 1.8F);
        part(r, "head_4", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -1.5F, 43.0F, -0.8F, 3, 3.6F, 1.6F);
        part(r, "head_tip", M_CRYSTAL, 0, 0, 0, 0, 0, 0, -0.7F, 46.6F, -0.6F, 1.4F, 2, 1.2F);
        part(r, "ridge", M_DARK, 0, 0, 0, 0, 0, 0, -0.6F, 29.8F, -1.6F, 1.2F, 16, 3.2F);
        part(r, "ridge_glow", M_ACCENT, 0, 0, 0, 0, 0, 0, -0.25F, 31.0F, -1.75F, 0.5F, 11, 3.5F);
        // teeth along both edges
        part(r, "tooth_l1", M_CRYSTAL, 3.4F, 34.0F, 0, 0, 0, -0.6F, 0.0F, -0.6F, -0.6F, 1.6F, 3.4F, 1.2F);
        part(r, "tooth_r1", M_CRYSTAL, -3.4F, 34.0F, 0, 0, 0, 0.6F, -1.6F, -0.6F, -0.6F, 1.6F, 3.4F, 1.2F);
        part(r, "tooth_l2", M_CRYSTAL, 2.6F, 39.0F, 0, 0, 0, -0.55F, 0.0F, -0.6F, -0.6F, 1.4F, 3.0F, 1.2F);
        part(r, "tooth_r2", M_CRYSTAL, -2.6F, 39.0F, 0, 0, 0, 0.55F, -1.4F, -0.6F, -0.6F, 1.4F, 3.0F, 1.2F);
        // split prongs rising beside the blade
        part(r, "prong_l", M_DARK, 3.0F, 28.0F, 0, 0, 0, -0.30F, -0.7F, 0.0F, -0.6F, 1.4F, 10, 1.2F);
        part(r, "prong_r", M_DARK, -3.0F, 28.0F, 0, 0, 0, 0.30F, -0.7F, 0.0F, -0.6F, 1.4F, 10, 1.2F);
        part(r, "prong_l_tip", M_ACCENT, 6.0F, 37.4F, 0, 0, 0, -0.30F, -0.4F, 0.0F, -0.4F, 0.8F, 2.2F, 0.8F);
        part(r, "prong_r_tip", M_ACCENT, -6.0F, 37.4F, 0, 0, 0, 0.30F, -0.4F, 0.0F, -0.4F, 0.8F, 2.2F, 0.8F);
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** Thin wrapper so the layers and the projectile renderer can draw the baked parts. */
    public static final class Baked {
        private final ModelPart root;

        public Baked(ModelPart root) { this.root = root; }

        public void render(PoseStack ps, VertexConsumer vc, int light, int overlay, float r, float g, float b, float a) {
            root.render(ps, vc, light, overlay, r, g, b, a);
        }
    }
}
