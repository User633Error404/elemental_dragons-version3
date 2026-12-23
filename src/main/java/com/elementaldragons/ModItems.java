package com.elementaldragons;

import com.elementaldragons.item.DragonFluteItem;
import com.elementaldragons.item.ElementalAxeItem;
import com.elementaldragons.item.ElementalSwordItem;
import com.elementaldragons.item.ElementalToolMaterial;
import com.elementaldragons.item.KingSigilItem;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.AxeItem;
import net.minecraft.item.BlockItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ShovelItem;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterial;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class ModItems {
    public static final Map<DragonType, Item> SCALES = new EnumMap<>(DragonType.class);
    public static final Map<DragonType, Item> SKINS = new EnumMap<>(DragonType.class);
    public static final Map<DragonType, Item> EGGS = new EnumMap<>(DragonType.class);
    public static final Map<DragonType, Item> BLOODS = new EnumMap<>(DragonType.class);
    public static final Map<DragonType, Item> INGOTS = new EnumMap<>(DragonType.class);
    public static final Map<DragonType, RegistryEntry<ArmorMaterial>> MATERIALS = new EnumMap<>(DragonType.class);

    public static Item DRAGON_BONE;
    public static Item DRAGON_STAFF;
    public static Item DRAGON_LURE;
    public static Item DRAGON_FLUTE;
    public static Item GROWTH_ELIXIR;
    public static Item FIRE_KING_HEART, WATER_KING_HEART, ELEMENTAL_KING_HEART;
    public static Item FIRE_KING_SIGIL, WATER_KING_SIGIL, ELEMENTAL_KING_SIGIL;

    private static final List<Item> ALL = new ArrayList<>();

    private static Item reg(String name, Item item) {
        Registry.register(Registries.ITEM, ElementalDragons.id(name), item);
        ALL.add(item);
        return item;
    }

    private static Item.Settings settings(DragonType t) {
        Item.Settings s = new Item.Settings();
        return t == DragonType.FIRE ? s.fireproof() : s;
    }

    /** Registra los cinco útiles de una familia de materiales. t == null -> hueso de dragón (sin efecto elemental). */
    private static void tools(String prefix, DragonType t, ToolMaterial m) {
        Item.Settings sw = settings(t).attributeModifiers(SwordItem.createAttributeModifiers(m, 3, -2.4f));
        reg(prefix + "_sword", t == null ? new SwordItem(m, sw) : new ElementalSwordItem(t, m, sw));
        reg(prefix + "_pickaxe", new PickaxeItem(m, settings(t).attributeModifiers(PickaxeItem.createAttributeModifiers(m, 1.0f, -2.8f))));
        Item.Settings ax = settings(t).attributeModifiers(AxeItem.createAttributeModifiers(m, 5.0f, -3.0f));
        reg(prefix + "_axe", t == null ? new AxeItem(m, ax) : new ElementalAxeItem(t, m, ax));
        reg(prefix + "_shovel", new ShovelItem(m, settings(t).attributeModifiers(ShovelItem.createAttributeModifiers(m, 1.5f, -3.0f))));
        reg(prefix + "_hoe", new HoeItem(m, settings(t).attributeModifiers(HoeItem.createAttributeModifiers(m, -3.0f, 0.0f))));
    }

    public static void register() {
        // Materiales base
        DRAGON_BONE = reg("dragon_bone", new Item(new Item.Settings()));

        for (DragonType t : DragonType.values()) {
            Item scale = reg(t.id + "_dragon_scale", new Item(settings(t)));
            Item skin = reg(t.id + "_dragon_skin", new Item(settings(t)));
            SCALES.put(t, scale);
            SKINS.put(t, skin);
            BLOODS.put(t, reg(t.id + "_dragon_blood", new Item(settings(t))));
            INGOTS.put(t, reg(t.id + "_dragonsteel_ingot", new Item(settings(t))));
            EGGS.put(t, reg(t.id + "_dragon_egg", new BlockItem(ModBlocks.EGGS.get(t), settings(t).maxCount(1))));

            ArmorMaterial material = new ArmorMaterial(
                    Map.of(ArmorItem.Type.BOOTS, 3, ArmorItem.Type.LEGGINGS, 6,
                            ArmorItem.Type.CHESTPLATE, 8, ArmorItem.Type.HELMET, 3, ArmorItem.Type.BODY, 11),
                    25,
                    SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.ofItems(skin),
                    List.of(new ArmorMaterial.Layer(ElementalDragons.id(t.id + "_dragon"))),
                    3.0f, 0.1f);
            RegistryEntry<ArmorMaterial> entry = Registry.registerReference(
                    Registries.ARMOR_MATERIAL, ElementalDragons.id(t.id + "_dragon"), material);
            MATERIALS.put(t, entry);

            for (ArmorItem.Type slot : new ArmorItem.Type[]{
                    ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS}) {
                reg(t.id + "_dragon_" + slot.getName(), new DragonArmorItem(t, entry, slot));
            }
        }

        // Herramientas y armas
        tools("dragonbone", null, ElementalToolMaterial.BONE);
        for (DragonType t : DragonType.values()) {
            tools(t.id + "_dragonsteel", t, ElementalToolMaterial.of(t));
        }

        // Objetos de doma y control
        DRAGON_STAFF = reg("dragon_staff", new Item(new Item.Settings().maxCount(1)));
        DRAGON_LURE = reg("dragon_lure", new Item(new Item.Settings().maxCount(16)));
        DRAGON_FLUTE = reg("dragon_flute", new DragonFluteItem(new Item.Settings().maxCount(1)));
        GROWTH_ELIXIR = reg("growth_elixir", new Item(new Item.Settings().maxCount(16)));

        // Reyes dragón: corazones (botín) y sellos de invocación
        Item.Settings heart = new Item.Settings().maxCount(1).fireproof().rarity(Rarity.EPIC);
        FIRE_KING_HEART = reg("fire_king_heart", new Item(heart));
        WATER_KING_HEART = reg("water_king_heart", new Item(new Item.Settings().maxCount(1).fireproof().rarity(Rarity.EPIC)));
        ELEMENTAL_KING_HEART = reg("elemental_king_heart", new Item(new Item.Settings().maxCount(1).fireproof().rarity(Rarity.EPIC)));
        FIRE_KING_SIGIL = reg("fire_king_sigil", new KingSigilItem(0, new Item.Settings().maxCount(1).fireproof().rarity(Rarity.EPIC)));
        WATER_KING_SIGIL = reg("water_king_sigil", new KingSigilItem(1, new Item.Settings().maxCount(1).fireproof().rarity(Rarity.EPIC)));
        ELEMENTAL_KING_SIGIL = reg("elemental_king_sigil", new KingSigilItem(2, new Item.Settings().maxCount(1).fireproof().rarity(Rarity.EPIC)));

        Registry.register(Registries.ITEM_GROUP, ElementalDragons.id("main"),
                FabricItemGroup.builder()
                        .displayName(Text.translatable("itemGroup.elemental_dragons"))
                        .icon(() -> new ItemStack(EGGS.get(DragonType.FIRE)))
                        .entries((ctx, entries) -> ALL.forEach(entries::add))
                        .build());
    }
}
