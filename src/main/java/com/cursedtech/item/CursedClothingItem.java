package com.cursedtech.item;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** Wearable cursed-energy-resistant cloth. Physical protection is handled by vanilla armor. */
public final class CursedClothingItem extends ArmorItem {
    private static final EquipmentSlot[] SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private final String outfit;
    private final int resistance;

    public CursedClothingItem(RegistryEntry<ArmorMaterial> material, Type type,
                              Settings settings, String outfit, int resistance) {
        super(material, type, settings);
        this.outfit = outfit;
        this.resistance = resistance;
    }

    public String outfit() { return outfit; }

    public static float reduceTechniqueDamage(LivingEntity target, float damage) {
        int resistance = 0;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = target.getEquippedStack(slot);
            if (stack.getItem() instanceof CursedClothingItem clothing && clothing.getSlotType() == slot) {
                resistance += clothing.resistance;
            }
        }
        return damage * (1f - Math.min(50, resistance) / 100f);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        tooltip.add(Text.translatable("item.cursedtech.clothing.resistance", resistance).formatted(Formatting.AQUA));
    }
}
