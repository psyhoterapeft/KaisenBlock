package com.cursedtech.registry;

import com.cursedtech.CursedTech;
import com.cursedtech.item.CursedClothingItem;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Rarity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ModClothing {
    public static final List<Item> ITEMS = new ArrayList<>();
    private static final RegistryEntry<ArmorMaterial> GOJO = material("gojo", 1, 5, 4, 2, 0);
    private static final RegistryEntry<ArmorMaterial> YUJI = material("yuji", 0, 4, 3, 2, 0);
    private static final RegistryEntry<ArmorMaterial> MEGUMI = material("megumi", 0, 4, 3, 2, 0);
    private static final RegistryEntry<ArmorMaterial> YUTA = material("yuta", 0, 6, 4, 2, 2);
    private static final RegistryEntry<ArmorMaterial> SUKUNA = material("sukuna", 0, 6, 5, 3, 2);
    private static final RegistryEntry<ArmorMaterial> TOJI = material("toji", 0, 7, 5, 3, 2);

    static {
        add("gojo_jacket", GOJO, ArmorItem.Type.CHESTPLATE, "gojo", 14, 25);
        add("gojo_trousers", GOJO, ArmorItem.Type.LEGGINGS, "gojo", 9, 25);
        add("gojo_boots", GOJO, ArmorItem.Type.BOOTS, "gojo", 5, 25);
        add("yuji_jacket", YUJI, ArmorItem.Type.CHESTPLATE, "yuji", 8, 18);
        add("yuji_trousers", YUJI, ArmorItem.Type.LEGGINGS, "yuji", 5, 18);
        add("yuji_boots", YUJI, ArmorItem.Type.BOOTS, "yuji", 3, 18);
        add("megumi_jacket", MEGUMI, ArmorItem.Type.CHESTPLATE, "megumi", 11, 20);
        add("megumi_trousers", MEGUMI, ArmorItem.Type.LEGGINGS, "megumi", 7, 20);
        add("megumi_boots", MEGUMI, ArmorItem.Type.BOOTS, "megumi", 5, 20);
        add("yuta_jacket", YUTA, ArmorItem.Type.CHESTPLATE, "yuta", 14, 28);
        add("yuta_trousers", YUTA, ArmorItem.Type.LEGGINGS, "yuta", 10, 28);
        add("yuta_boots", YUTA, ArmorItem.Type.BOOTS, "yuta", 6, 28);
        add("sukuna_jacket", SUKUNA, ArmorItem.Type.CHESTPLATE, "sukuna", 17, 30);
        add("sukuna_trousers", SUKUNA, ArmorItem.Type.LEGGINGS, "sukuna", 12, 30);
        add("sukuna_boots", SUKUNA, ArmorItem.Type.BOOTS, "sukuna", 7, 30);
        add("toji_jacket", TOJI, ArmorItem.Type.CHESTPLATE, "toji", 6, 30);
        add("toji_trousers", TOJI, ArmorItem.Type.LEGGINGS, "toji", 4, 30);
        add("toji_boots", TOJI, ArmorItem.Type.BOOTS, "toji", 2, 30);
        add("gojo_blindfold", GOJO, ArmorItem.Type.HELMET, "gojo", 5, 25);
    }

    private ModClothing() {}

    private static RegistryEntry<ArmorMaterial> material(String name, int head, int chest, int legs, int feet, float toughness) {
        return Registry.registerReference(Registries.ARMOR_MATERIAL, CursedTech.id(name + "_cloth"),
            new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, head, ArmorItem.Type.CHESTPLATE, chest,
                ArmorItem.Type.LEGGINGS, legs, ArmorItem.Type.BOOTS, feet, ArmorItem.Type.BODY, 0),
                14, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, () -> Ingredient.ofItems(Items.LEATHER),
                List.of(new ArmorMaterial.Layer(CursedTech.id(name + "_cloth"))), toughness, 0f));
    }

    private static void add(String id, RegistryEntry<ArmorMaterial> material, ArmorItem.Type type,
                            String outfit, int resistance, int durabilityMultiplier) {
        Item item = new CursedClothingItem(material, type,
            new Item.Settings().maxDamage(type.getMaxDamage(durabilityMultiplier)).rarity(Rarity.RARE),
            outfit, resistance);
        ITEMS.add(Registry.register(Registries.ITEM, CursedTech.id(id), item));
    }

    public static void init() {}
}
