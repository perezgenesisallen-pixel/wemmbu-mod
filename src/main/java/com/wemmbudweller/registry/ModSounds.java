package com.wemmbudweller.registry;

import com.wemmbudweller.WemmbuDwellerMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, WemmbuDwellerMod.MODID);

    public static final RegistryObject<SoundEvent> AMBIENT = reg("entity.dweller.ambient");
    public static final RegistryObject<SoundEvent> ECHO = reg("entity.dweller.echo");
    public static final RegistryObject<SoundEvent> HURT = reg("entity.dweller.hurt");
    public static final RegistryObject<SoundEvent> DEATH = reg("entity.dweller.death");
    public static final RegistryObject<SoundEvent> STEP = reg("entity.dweller.step");
    public static final RegistryObject<SoundEvent> FLAIL_RATTLE = reg("entity.dweller.flail_rattle");
    public static final RegistryObject<SoundEvent> FLAIL_SWING = reg("entity.dweller.flail_swing");
    public static final RegistryObject<SoundEvent> FLAIL_SLAM = reg("entity.dweller.flail_slam");
    public static final RegistryObject<SoundEvent> TELEPORT = reg("entity.dweller.teleport");
    public static final RegistryObject<SoundEvent> HUNT_START = reg("entity.dweller.hunt_start");
    public static final RegistryObject<SoundEvent> VANISH = reg("entity.dweller.vanish");
    public static final RegistryObject<SoundEvent> AWAKEN = reg("entity.dweller.awaken");
    public static final RegistryObject<SoundEvent> STALK = reg("entity.dweller.stalk");
    public static final RegistryObject<SoundEvent> HEAVY_STEP = reg("entity.dweller.heavy_step");
    public static final RegistryObject<SoundEvent> CHAIN_LOOP = reg("entity.dweller.chain_loop");
    public static final RegistryObject<SoundEvent> FLAIL_SWING_HEAVY = reg("entity.dweller.flail_swing_heavy");
    public static final RegistryObject<SoundEvent> FLAIL_IMPACT = reg("entity.dweller.flail_impact");
    public static final RegistryObject<SoundEvent> BREATH = reg("entity.dweller.breath");
    public static final RegistryObject<SoundEvent> DISTORTED = reg("entity.dweller.distorted");
    public static final RegistryObject<SoundEvent> ATTACK_WARNING = reg("entity.dweller.attack_warning");
    public static final RegistryObject<SoundEvent> DESPAWN = reg("entity.dweller.despawn");
    public static final RegistryObject<SoundEvent> SPEAR_APPEAR_DIAMOND = reg("entity.dweller.spear_appear_diamond");
    public static final RegistryObject<SoundEvent> SPEAR_APPEAR_NETHERITE = reg("entity.dweller.spear_appear_netherite");
    public static final RegistryObject<SoundEvent> ROD_CAST = reg("entity.dweller.rod_cast");
    public static final RegistryObject<SoundEvent> ROD_HOOK = reg("entity.dweller.rod_hook");
    public static final RegistryObject<SoundEvent> ROD_REEL = reg("entity.dweller.rod_reel");
    public static final RegistryObject<SoundEvent> ROD_SNAP = reg("entity.dweller.rod_snap");
    public static final RegistryObject<SoundEvent> WEAPON_SWITCH = reg("entity.dweller.weapon_switch");
    public static final RegistryObject<SoundEvent> SPEAR_THRUST = reg("entity.dweller.spear_thrust");
    public static final RegistryObject<SoundEvent> SPEAR_THROW = reg("entity.dweller.spear_throw");
    public static final RegistryObject<SoundEvent> SPEAR_IMPACT_DIAMOND = reg("entity.dweller.spear_impact_diamond");
    public static final RegistryObject<SoundEvent> SPEAR_IMPACT_NETHERITE = reg("entity.dweller.spear_impact_netherite");
    public static final RegistryObject<SoundEvent> SPEAR_RECALL = reg("entity.dweller.spear_recall");
    public static final RegistryObject<SoundEvent> SPEAR_ABILITY_DIAMOND = reg("entity.dweller.spear_ability_diamond");
    public static final RegistryObject<SoundEvent> SPEAR_ABILITY_NETHERITE = reg("entity.dweller.spear_ability_netherite");
    public static final RegistryObject<SoundEvent> NETHERITE_HUNT = reg("entity.dweller.netherite_hunt");
    // Berserker Fury Mode: the 1.5 s activation scream, the separate seamless chase loop and the short extra roar
    public static final RegistryObject<SoundEvent> BERSERK_SCREAM = reg("entity.dweller.berserk_scream");
    public static final RegistryObject<SoundEvent> BERSERK_LOOP = reg("entity.dweller.berserk_loop");
    public static final RegistryObject<SoundEvent> BERSERK_ROAR = reg("entity.dweller.berserk_roar");
    // Sound library layers (see LibrarySounds): played on top of the original sounds
    public static final RegistryObject<SoundEvent> LIB_IDLE = reg("entity.dweller.lib_idle");
    public static final RegistryObject<SoundEvent> LIB_CHASE_LOOP = reg("entity.dweller.lib_chase_loop");
    public static final RegistryObject<SoundEvent> LIB_GROWL = reg("entity.dweller.lib_growl");
    public static final RegistryObject<SoundEvent> LIB_STEP = reg("entity.dweller.lib_step");
    public static final RegistryObject<SoundEvent> LIB_SWING = reg("entity.dweller.lib_swing");
    public static final RegistryObject<SoundEvent> LIB_CRACK = reg("entity.dweller.lib_crack");
    public static final RegistryObject<SoundEvent> LIB_IMPACT = reg("entity.dweller.lib_impact");
    public static final RegistryObject<SoundEvent> LIB_HURT = reg("entity.dweller.lib_hurt");
    public static final RegistryObject<SoundEvent> LIB_AWAKEN = reg("entity.dweller.lib_awaken");
    public static final RegistryObject<SoundEvent> LIB_TRANSFORM = reg("entity.dweller.lib_transform");
    public static final RegistryObject<SoundEvent> LIB_SCREAM = reg("entity.dweller.lib_scream");
    public static final RegistryObject<SoundEvent> LIB_WARP = reg("entity.dweller.lib_warp");
    public static final RegistryObject<SoundEvent> LIB_TELEPORT = reg("entity.dweller.lib_teleport");
    public static final RegistryObject<SoundEvent> LIB_TP_WARP = reg("entity.dweller.lib_tp_warp");
    public static final RegistryObject<SoundEvent> LIB_TP_WARP3 = reg("entity.dweller.lib_tp_warp3");
    public static final RegistryObject<SoundEvent> LIB_TP_BLITZ = reg("entity.dweller.lib_tp_blitz");
    public static final RegistryObject<SoundEvent> LIB_TP_BLITZ2 = reg("entity.dweller.lib_tp_blitz2");
    public static final RegistryObject<SoundEvent> LIB_TP_FAIL = reg("entity.dweller.lib_tp_fail");
    public static final RegistryObject<SoundEvent> LIB_CHARGE = reg("entity.dweller.lib_charge");
    public static final RegistryObject<SoundEvent> LIB_LASER = reg("entity.dweller.lib_laser");
    public static final RegistryObject<SoundEvent> LIB_SHOCKWAVE = reg("entity.dweller.lib_shockwave");
    public static final RegistryObject<SoundEvent> LIB_ORB = reg("entity.dweller.lib_orb");

    private static RegistryObject<SoundEvent> reg(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(WemmbuDwellerMod.MODID, name)));
    }

    private ModSounds() {}
}
