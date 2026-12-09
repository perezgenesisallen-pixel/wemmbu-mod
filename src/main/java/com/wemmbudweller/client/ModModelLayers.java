package com.wemmbudweller.client;

import com.wemmbudweller.WemmbuDwellerMod;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;

public final class ModModelLayers {
    public static final ModelLayerLocation DWELLER =
            new ModelLayerLocation(new ResourceLocation(WemmbuDwellerMod.MODID, "wemmbu_dweller"), "main");

    private ModModelLayers() {}
}
