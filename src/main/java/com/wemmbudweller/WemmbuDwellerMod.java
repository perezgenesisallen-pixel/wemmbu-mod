package com.wemmbudweller;

import com.mojang.logging.LogUtils;
import com.wemmbudweller.config.WemmbuClientConfig;
import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.network.ModNetwork;
import com.wemmbudweller.registry.ModEntities;
import com.wemmbudweller.registry.ModItems;
import com.wemmbudweller.registry.ModSounds;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(WemmbuDwellerMod.MODID)
public class WemmbuDwellerMod {
    public static final String MODID = "wemmbu_dweller";
    public static final Logger LOGGER = LogUtils.getLogger();

    public WemmbuDwellerMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModEntities.ENTITIES.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, WemmbuConfig.SPEC, "wemmbu_dweller-common.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, WemmbuClientConfig.SPEC, "wemmbu_dweller-client.toml");
        modBus.addListener(this::commonSetup);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModNetwork::register);
    }
}
