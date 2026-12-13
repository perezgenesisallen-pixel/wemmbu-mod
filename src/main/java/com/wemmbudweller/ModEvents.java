package com.wemmbudweller;

import com.wemmbudweller.command.WemmbuCommand;
import com.wemmbudweller.entity.FalseWemmbuEntity;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.registry.ModEntities;
import com.wemmbudweller.registry.ModItems;
import com.wemmbudweller.config.WemmbuConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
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
            e.put(ModEntities.DOPPELGANGER.get(), FalseWemmbuEntity.createAttributes().build());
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
            if (e.getTabKey() == CreativeModeTabs.COMBAT) {
                e.accept(ModItems.WEMMBU_CROWN);
            }
        }
    }

    @Mod.EventBusSubscriber(modid = WemmbuDwellerMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeBus {
        /** Egg bait: an egg landing near him distracts him for a while. */
        @SubscribeEvent
        public static void eggs(ProjectileImpactEvent e) {
            if (!(e.getProjectile() instanceof ThrownEgg egg) || !(egg.level() instanceof ServerLevel sl)) return;
            if (!WemmbuConfig.EGG_BAIT_ENABLED.get()) return;
            Vec3 at = e.getRayTraceResult().getLocation();
            for (WemmbuDwellerEntity d : sl.getEntitiesOfClass(WemmbuDwellerEntity.class, new AABB(BlockPos.containing(at)).inflate(10))) {
                d.getDwellerBrain().distract(sl, at);
            }
        }

        @SubscribeEvent
        public static void levelTick(net.minecraftforge.event.TickEvent.LevelTickEvent e) {
            if (e.phase == net.minecraftforge.event.TickEvent.Phase.END && e.level instanceof ServerLevel sl) { DwellerSpawner.tick(sl); com.wemmbudweller.entity.ability.SpearFx.tick(sl); }
        }

        /** Berserker Mode needs him to be unable to hit the player: any damage he deals to the player he hunts resets the hit counter. */
        @SubscribeEvent
        public static void dwellerHitPlayer(net.minecraftforge.event.entity.living.LivingDamageEvent e) {
            if (e.getAmount() <= 0.0F || !(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p)) return;
            if (e.getSource().getEntity() instanceof WemmbuDwellerEntity d) d.getDwellerBrain().berserk.onDwellerHitPlayer(p.getUUID());
        }

        @SubscribeEvent
        public static void commands(RegisterCommandsEvent e) {
            WemmbuCommand.register(e.getDispatcher());
        }
    }
}
