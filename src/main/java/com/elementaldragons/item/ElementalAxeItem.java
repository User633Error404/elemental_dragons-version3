package com.elementaldragons.item;

import com.elementaldragons.DragonType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ToolMaterial;

public class ElementalAxeItem extends AxeItem {
    private final DragonType type;

    public ElementalAxeItem(DragonType type, ToolMaterial material, Item.Settings settings) {
        super(material, settings);
        this.type = type;
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        ElementalEffects.onHit(type, target, attacker);
        return super.postHit(stack, target, attacker);
    }
}
