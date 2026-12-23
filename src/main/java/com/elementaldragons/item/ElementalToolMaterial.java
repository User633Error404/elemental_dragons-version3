package com.elementaldragons.item;

import com.elementaldragons.DragonType;
import com.elementaldragons.ModItems;
import net.minecraft.block.Block;
import net.minecraft.item.ToolMaterial;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;

import java.util.function.Supplier;

public enum ElementalToolMaterial implements ToolMaterial {
    BONE(1800, 8.0f, 3.5f, BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 18, () -> Ingredient.ofItems(ModItems.DRAGON_BONE)),
    FIRE(2800, 9.0f, 4.5f, BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 22, () -> Ingredient.ofItems(ModItems.INGOTS.get(DragonType.FIRE))),
    ICE(2800, 9.0f, 4.5f, BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 22, () -> Ingredient.ofItems(ModItems.INGOTS.get(DragonType.ICE))),
    LIGHTNING(2800, 9.0f, 4.5f, BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 22, () -> Ingredient.ofItems(ModItems.INGOTS.get(DragonType.LIGHTNING)));

    private final int durability;
    private final float speed;
    private final float damage;
    private final TagKey<Block> inverseTag;
    private final int enchantability;
    private final Supplier<Ingredient> repair;

    ElementalToolMaterial(int durability, float speed, float damage, TagKey<Block> inverseTag, int enchantability, Supplier<Ingredient> repair) {
        this.durability = durability;
        this.speed = speed;
        this.damage = damage;
        this.inverseTag = inverseTag;
        this.enchantability = enchantability;
        this.repair = repair;
    }

    public static ElementalToolMaterial of(DragonType t) {
        return switch (t) {
            case FIRE -> FIRE;
            case ICE -> ICE;
            case LIGHTNING -> LIGHTNING;
        };
    }

    @Override public int getDurability() { return durability; }
    @Override public float getMiningSpeedMultiplier() { return speed; }
    @Override public float getAttackDamage() { return damage; }
    @Override public TagKey<Block> getInverseTag() { return inverseTag; }
    @Override public int getEnchantability() { return enchantability; }
    @Override public Ingredient getRepairIngredient() { return repair.get(); }
}
