package com.wemmbudweller.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Sovereign Crown of Wemmbu: a trophy dropped by the Dweller. Right-click to wear it on the head.
 * While worn it grants Resistance I and burns away the Dweller's Darkness.
 */
public class SovereignCrownItem extends Item implements Equipable {
    public SovereignCrownItem(Properties props) {
        super(props);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() { return EquipmentSlot.HEAD; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return this.swapWithEquipmentSlot(this, level, player, hand);
    }

    @Override
    public void onArmorTick(ItemStack stack, Level level, Player player) {
        if (level.isClientSide || player.tickCount % 20 != 0) return;
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, false, true));
        player.removeEffect(MobEffects.DARKNESS);
    }

    @Override
    public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.wemmbu_dweller.wemmbu_crown.lore1").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.wemmbu_dweller.wemmbu_crown.lore2").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.wemmbu_dweller.wemmbu_crown.worn").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.wemmbu_dweller.wemmbu_crown.effect1").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.wemmbu_dweller.wemmbu_crown.effect2").withStyle(ChatFormatting.GOLD));
    }
}
