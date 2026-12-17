package com.wemmbudweller.registry;

import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.entity.DoppelgangerEntity;
import com.wemmbudweller.entity.DwellerHookEntity;
import com.wemmbudweller.entity.DwellerSpearEntity;
import com.wemmbudweller.entity.FalseWemmbuEntity;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, WemmbuDwellerMod.MODID);

    public static final RegistryObject<EntityType<WemmbuDwellerEntity>> WEMMBU_DWELLER = ENTITIES.register("wemmbu_dweller",
            () -> EntityType.Builder.of(WemmbuDwellerEntity::new, MobCategory.MONSTER)
                    .sized(0.7F, 3.9F)
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .fireImmune()
                    .build("wemmbu_dweller"));

    public static final RegistryObject<EntityType<FalseWemmbuEntity>> FALSE_WEMMBU = ENTITIES.register("false_wemmbu",
            () -> EntityType.Builder.of(FalseWemmbuEntity::new, MobCategory.MISC)
                    .sized(0.7F, 3.9F)
                    .clientTrackingRange(12)
                    .noSave()
                    .fireImmune()
                    .build("false_wemmbu"));

    public static final RegistryObject<EntityType<DoppelgangerEntity>> DOPPELGANGER = ENTITIES.register("doppelganger",
            () -> EntityType.Builder.of(DoppelgangerEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(12)
                    .noSave()
                    .fireImmune()
                    .build("doppelganger"));

    public static final RegistryObject<EntityType<DwellerSpearEntity>> DWELLER_SPEAR = ENTITIES.register("dweller_spear",
            () -> EntityType.Builder.<DwellerSpearEntity>of(DwellerSpearEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .noSave()
                    .fireImmune()
                    .build("dweller_spear"));

    public static final RegistryObject<EntityType<DwellerHookEntity>> DWELLER_HOOK = ENTITIES.register("dweller_hook",
            () -> EntityType.Builder.<DwellerHookEntity>of(DwellerHookEntity::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .noSave()
                    .fireImmune()
                    .build("dweller_hook"));

    private ModEntities() {}
}
