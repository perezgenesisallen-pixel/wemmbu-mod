package com.wemmbudweller.client;

import com.wemmbudweller.WemmbuDwellerMod;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;

public final class ModModelLayers {
    public static final ModelLayerLocation DWELLER =
            new ModelLayerLocation(new ResourceLocation(WemmbuDwellerMod.MODID, "wemmbu_dweller"), "main");

    public static final ModelLayerLocation SPEAR_DIAMOND =
            new ModelLayerLocation(new ResourceLocation(WemmbuDwellerMod.MODID, "spear_diamond"), "main");
    public static final ModelLayerLocation SPEAR_NETHERITE =
            new ModelLayerLocation(new ResourceLocation(WemmbuDwellerMod.MODID, "spear_netherite"), "main");

    private ModModelLayers() {}
}
