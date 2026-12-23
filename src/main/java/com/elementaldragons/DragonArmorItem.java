package com.elementaldragons;

import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.Item;
import net.minecraft.registry.entry.RegistryEntry;

public class DragonArmorItem extends ArmorItem {
    public final DragonType type;

    public DragonArmorItem(DragonType type, RegistryEntry<ArmorMaterial> material, ArmorItem.Type slot) {
        super(material, slot, settings(type, slot));
        this.type = type;
    }

    private static Item.Settings settings(DragonType type, ArmorItem.Type slot) {
        Item.Settings s = new Item.Settings().maxDamage(slot.getMaxDamage(37));
        return type == DragonType.FIRE ? s.fireproof() : s;
    }
}
