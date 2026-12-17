package com.wemmbudweller.client;

import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.client.model.WemmbuDwellerModel;
import com.wemmbudweller.client.render.FalseWemmbuRenderer;
import com.wemmbudweller.client.render.WemmbuDwellerRenderer;
import com.wemmbudweller.registry.ModEntities;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = WemmbuDwellerMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(ModModelLayers.DWELLER, WemmbuDwellerModel::createBodyLayer);
        e.registerLayerDefinition(ModModelLayers.SPEAR_DIAMOND, com.wemmbudweller.client.model.SpearModels::diamond);
        e.registerLayerDefinition(ModModelLayers.SPEAR_NETHERITE, com.wemmbudweller.client.model.SpearModels::netherite);
        e.registerLayerDefinition(ModModelLayers.ROD, com.wemmbudweller.client.model.RodModels::rod);
        e.registerLayerDefinition(ModModelLayers.HOOK, com.wemmbudweller.client.model.RodModels::hook);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModEntities.WEMMBU_DWELLER.get(), WemmbuDwellerRenderer::new);
        e.registerEntityRenderer(ModEntities.FALSE_WEMMBU.get(), FalseWemmbuRenderer::new);
        e.registerEntityRenderer(ModEntities.DWELLER_SPEAR.get(), com.wemmbudweller.client.render.DwellerSpearRenderer::new);
        e.registerEntityRenderer(ModEntities.DWELLER_HOOK.get(), com.wemmbudweller.client.render.DwellerHookRenderer::new);
        e.registerEntityRenderer(ModEntities.DOPPELGANGER.get(), com.wemmbudweller.client.render.DoppelgangerRenderer::new);
    }
}
