package com.wemmbudweller.registry;

import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.item.SovereignCrownItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, WemmbuDwellerMod.MODID);

    public static final RegistryObject<Item> DWELLER_SPAWN_EGG = ITEMS.register("wemmbu_dweller_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.WEMMBU_DWELLER, 0x0B0B12, 0x8A3CFF, new Item.Properties()));

    public static final RegistryObject<Item> WEMMBU_CROWN = ITEMS.register("wemmbu_crown",
            () -> new SovereignCrownItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    private ModItems() {}
}
