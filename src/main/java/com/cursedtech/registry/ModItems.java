package com.cursedtech.registry;

import com.cursedtech.CursedTech;
import com.cursedtech.item.InvertedSpearItem;
import com.cursedtech.item.KatanaItem;
import com.cursedtech.item.PlayfulCloudItem;
import com.cursedtech.item.RikaRingItem;
import com.cursedtech.item.YutaKatanaItem;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;

public final class ModItems {
    public static final Item KATANA = register("katana", new KatanaItem(new Item.Settings().fireproof().rarity(Rarity.RARE)));
    public static final Item INVERTED_SPEAR = register("inverted_spear", new InvertedSpearItem(new Item.Settings().fireproof().rarity(Rarity.EPIC)));
    public static final Item PLAYFUL_CLOUD = register("playful_cloud", new PlayfulCloudItem(new Item.Settings().fireproof().rarity(Rarity.EPIC)));
    public static final Item YUTA_KATANA = register("yuta_katana", new YutaKatanaItem(new Item.Settings().fireproof().rarity(Rarity.EPIC)));
    public static final Item RIKA_RING = register("rika_ring", new RikaRingItem(new Item.Settings().maxCount(1).fireproof().rarity(Rarity.EPIC)));
    public static final Item CURSED_SPIRIT_SPAWN_EGG = register("cursed_spirit_spawn_egg",
        new SpawnEggItem(ModEntities.CURSED_SPIRIT, 0x2B1B3D, 0x9B30FF, new Item.Settings()));
    public static final Item JOGO_SPAWN_EGG = register("jogo_spawn_egg",
        new SpawnEggItem(ModEntities.JOGO, 0x6B5A3A, 0xFF5A00, new Item.Settings()));

    public static final ItemGroup GROUP = Registry.register(Registries.ITEM_GROUP, CursedTech.id("main"),
        FabricItemGroup.builder()
            .icon(() -> new ItemStack(KATANA))
            .displayName(Text.translatable("itemGroup.cursedtech"))
            .entries((context, entries) -> {
                entries.add(KATANA);
                entries.add(INVERTED_SPEAR);
                entries.add(PLAYFUL_CLOUD);
                entries.add(YUTA_KATANA);
                entries.add(RIKA_RING);
                ModClothing.ITEMS.forEach(entries::add);
                entries.add(CURSED_SPIRIT_SPAWN_EGG);
                entries.add(JOGO_SPAWN_EGG);
            })
            .build());

    private ModItems() {}

    private static Item register(String name, Item item) {
        return Registry.register(Registries.ITEM, CursedTech.id(name), item);
    }

    public static void init() { ModClothing.init(); }
}
