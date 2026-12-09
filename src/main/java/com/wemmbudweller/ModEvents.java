package com.wemmbudweller;

import com.wemmbudweller.command.WemmbuCommand;
import com.wemmbudweller.entity.FalseWemmbuEntity;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.registry.ModEntities;
import com.wemmbudweller.registry.ModItems;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Common-side registration hooks (both buses). */
public final class ModEvents {
    private ModEvents() {}

    @Mod.EventBusSubscriber(modid = WemmbuDwellerMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void attributes(EntityAttributeCreationEvent e) {
            e.put(ModEntities.WEMMBU_DWELLER.get(), WemmbuDwellerEntity.createAttributes().build());
            e.put(ModEntities.FALSE_WEMMBU.get(), FalseWemmbuEntity.createAttributes().build());
        }

        @SubscribeEvent
        public static void spawnPlacements(SpawnPlacementRegisterEvent e) {
            e.register(ModEntities.WEMMBU_DWELLER.get(), SpawnPlacements.Type.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, WemmbuDwellerEntity::checkSpawnRules,
                    SpawnPlacementRegisterEvent.Operation.REPLACE);
        }

        @SubscribeEvent
        public static void creativeTabs(BuildCreativeModeTabContentsEvent e) {
            if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                e.accept(ModItems.DWELLER_SPAWN_EGG);
            }
        }
    }

    @Mod.EventBusSubscriber(modid = WemmbuDwellerMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void commands(RegisterCommandsEvent e) {
            WemmbuCommand.register(e.getDispatcher());
        }
    }
}
