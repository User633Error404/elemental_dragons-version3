package com.elementaldragons;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;

import java.util.EnumMap;
import java.util.Map;

public class ModBlocks {
    public static final Map<DragonType, Block> EGGS = new EnumMap<>(DragonType.class);

    public static void register() {
        for (DragonType t : DragonType.values()) {
            Block b = new DragonEggBlock(t, AbstractBlock.Settings.create()
                    .strength(2.0f, 6.0f)
                    .nonOpaque()
                    .sounds(BlockSoundGroup.STONE)
                    .luminance(s -> 5));
            Registry.register(Registries.BLOCK, ElementalDragons.id(t.id + "_dragon_egg"), b);
            EGGS.put(t, b);
        }
    }
}
