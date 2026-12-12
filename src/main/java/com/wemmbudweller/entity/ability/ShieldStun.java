package com.wemmbudweller.entity.ability;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Every one of his hits has a 10 % chance to knock a raised shield out of use (the 5 second axe stun). */
public final class ShieldStun {
    public static final float CHANCE = 0.10F;

    private ShieldStun() {}

    /** Call right after the hit landed on the victim. {@code wasBlocking} is read before the hit. */
    public static void roll(LivingEntity victim, boolean wasBlocking) {
        if (!wasBlocking || !(victim instanceof Player p) || victim.getRandom().nextFloat() >= CHANCE) return;
        ItemStack use = p.getUseItem();
        if (!use.is(Items.SHIELD) && !p.isBlocking()) return;
        p.getCooldowns().addCooldown(Items.SHIELD, 100);
        p.stopUsingItem();
        p.level().broadcastEntityEvent(p, (byte) 30);   // shield-break sound and particles
    }
}
