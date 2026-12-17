package com.wemmbudweller.client.model;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Wemmbu's fishing rod and its hook, both built from real cubes. The rod is authored in the weapon bone's frame, exactly like the spears: the
 * shaft runs along +y through the origin (the point inside the fist), the tip is at +y 46 px ({@link com.wemmbudweller.entity.ability.RodPose#TIP})
 * and the butt at -y 10 px. The reel is a bobbin that wraps the rod, so it reads correctly whichever way the wrist rolls. The hook is authored
 * with its line eye at +y and the barb at -y, around its own origin. UV: the 64x64 atlas painted by tools/generate_rod.py, regions
 * WOOD (0,0,8,60), GRIP (8,0,12,24), METAL (20,0,16,16), ACCENT (36,0,16,16), DARK (20,16,16,16).
 */
public final class RodModels {
    private RodModels() {}

    private static final int[] WOOD = {0, 0}, GRIP = {8, 0}, METAL = {20, 0}, ACCENT = {36, 0}, DARK = {20, 16};

    private static void part(PartDefinition root, String name, int[] mat, float ox, float oy, float oz, float rx, float ry, float rz,
                             float x, float y, float z, float w, float h, float d) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(mat[0], mat[1]).addBox(x, y, z, w, h, d),
                PartPose.offsetAndRotation(ox, oy, oz, rx, ry, rz));
    }

    public static LayerDefinition rod() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        // tapering, slightly crooked blank
        part(r, "blank_low", WOOD, 0, 0, 0, 0, 0, 0, -0.9F, -10.0F, -0.9F, 1.8F, 26, 1.8F);
        part(r, "blank_mid", WOOD, 0, 16, 0, 0, 0, 0.012F, -0.7F, 0.0F, -0.7F, 1.4F, 16, 1.4F);
        part(r, "blank_tip", WOOD, 0, 32, 0, 0, 0, 0.03F, -0.5F, 0.0F, -0.5F, 1.0F, 13.2F, 1.0F);
        part(r, "tip_bead", ACCENT, 0, 45.0F, 0, 0, 0, 0.03F, -0.8F, 0.0F, -0.8F, 1.6F, 1.0F, 1.6F);
        // handle, butt and wrapped bands
        part(r, "grip", GRIP, 0, 0, 0, 0, 0, 0, -1.3F, -10.0F, -1.3F, 2.6F, 14, 2.6F);
        part(r, "butt_cap", METAL, 0, 0, 0, 0, 0, 0, -1.5F, -11.2F, -1.5F, 3, 1.2F, 3);
        part(r, "band_1", METAL, 0, 0, 0, 0, 0, 0, -1.45F, -6.0F, -1.45F, 2.9F, 0.8F, 2.9F);
        part(r, "band_2", METAL, 0, 0, 0, 0, 0, 0, -1.45F, -2.0F, -1.45F, 2.9F, 0.8F, 2.9F);
        part(r, "collar", METAL, 0, 0, 0, 0, 0, 0, -1.6F, 4.0F, -1.6F, 3.2F, 1.0F, 3.2F);
        // the reel: a bobbin around the rod, with a crank on his left side
        part(r, "reel_flange_a", METAL, 0, 0, 0, 0, 0, 0, -2.0F, 6.0F, -2.0F, 4, 0.8F, 4);
        part(r, "reel_spool", DARK, 0, 0, 0, 0, 0, 0, -1.5F, 6.8F, -1.5F, 3, 2.4F, 3);
        part(r, "reel_line", ACCENT, 0, 0, 0, 0, 0, 0, -1.7F, 7.2F, -1.7F, 3.4F, 1.6F, 3.4F);
        part(r, "reel_flange_b", METAL, 0, 0, 0, 0, 0, 0, -2.0F, 9.2F, -2.0F, 4, 0.8F, 4);
        part(r, "crank_arm", METAL, 0, 0, 0, 0, 0, 0, 1.8F, 7.6F, -0.4F, 3, 0.8F, 0.8F);
        part(r, "crank_knob", ACCENT, 0, 0, 0, 0, 0, 0, 4.2F, 7.2F, -0.7F, 1.4F, 1.6F, 1.4F);
        part(r, "reel_foot", METAL, 0, 0, 0, 0, 0, 0, -0.6F, 4.8F, 1.2F, 1.2F, 2.0F, 1.2F);
        // line guides standing off the rod, getting smaller toward the tip
        part(r, "guide_1", METAL, 0, 0, 0, 0, 0, 0, -0.35F, 12.0F, -2.2F, 0.7F, 0.7F, 1.6F);
        part(r, "guide_2", METAL, 0, 0, 0, 0, 0, 0, -0.35F, 20.0F, -2.0F, 0.7F, 0.7F, 1.4F);
        part(r, "guide_3", METAL, 0, 0, 0, 0, 0, 0, -0.3F, 28.0F, -1.7F, 0.6F, 0.6F, 1.2F);
        part(r, "guide_4", METAL, 0, 0, 0, 0, 0, 0, -0.3F, 36.0F, -1.5F, 0.6F, 0.6F, 1.0F);
        // the corruption: a crooked bone splinter growing out of the blank and a knot of the line
        part(r, "splinter", DARK, 0.9F, 24.0F, 0, 0.1F, 0.0F, -0.45F, -0.4F, 0.0F, -0.4F, 0.8F, 6, 0.8F);
        part(r, "knot", ACCENT, 0, 16.5F, 0, 0, 0, 0, -1.0F, 0.0F, -1.0F, 2.0F, 1.2F, 2.0F);
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** Eye at +y (the line ties on here), shank down to the bend, barb curling back up on +x. Centre = the middle of the shank. */
    public static LayerDefinition hook() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        part(r, "eye", METAL, 0, 0, 0, 0, 0, 0, -1.4F, 4.4F, -0.5F, 2.8F, 0.8F, 1.0F);
        part(r, "eye_l", METAL, 0, 0, 0, 0, 0, 0, -1.4F, 4.4F, -0.5F, 0.8F, 2.6F, 1.0F);
        part(r, "eye_r", METAL, 0, 0, 0, 0, 0, 0, 0.6F, 4.4F, -0.5F, 0.8F, 2.6F, 1.0F);
        part(r, "shank", METAL, 0, 0, 0, 0, 0, 0, -0.6F, -4.6F, -0.6F, 1.2F, 9.2F, 1.2F);
        part(r, "wrap", ACCENT, 0, 0, 0, 0, 0, 0, -0.9F, 1.6F, -0.9F, 1.8F, 1.4F, 1.8F);
        part(r, "bend", METAL, 0, 0, 0, 0, 0, 0, -0.6F, -6.0F, -0.6F, 3.6F, 1.4F, 1.2F);
        part(r, "arm", METAL, 0, 0, 0, 0, 0, 0, 2.0F, -6.0F, -0.6F, 1.2F, 5.0F, 1.2F);
        part(r, "barb", DARK, 2.6F, -1.0F, 0, 0, 0, 0.0F, -0.6F, 0.0F, -0.6F, 1.2F, 2.4F, 1.2F);
        part(r, "barb_tip", METAL, 2.6F, 1.2F, 0, 0, 0, -0.5F, -0.4F, 0.0F, -0.4F, 0.8F, 1.4F, 0.8F);
        part(r, "spur", METAL, 0, 0, 0, 0, 0, 0.6F, -1.5F, -3.4F, -0.5F, 1.2F, 2.0F, 1.0F);
        return LayerDefinition.create(mesh, 64, 64);
    }
}
