package com.elementaldragons;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.PlacedFeature;

/** Campos de batalla de los reyes dragón: se generan solos en el mundo con el rey durmiendo en el centro. */
public class ModWorldgen {
    private static RegistryKey<PlacedFeature> key(String name) {
        return RegistryKey.of(RegistryKeys.PLACED_FEATURE, ElementalDragons.id(name));
    }

    public static void register() {
        String[] ids = {"fire_arena", "water_arena", "elemental_arena"};
        for (int k = 0; k < ids.length; k++) {
            Registry.register(Registries.FEATURE, ElementalDragons.id(ids[k]), new KingArenaFeature(k));
        }
        // Pyrorax: desiertos y mesas. Talassor: mar profundo. Arcanus: cumbres.
        BiomeModifications.addFeature(BiomeSelectors.tag(BiomeTags.IS_BADLANDS).or(BiomeSelectors.includeByKey(BiomeKeys.DESERT)),
                GenerationStep.Feature.SURFACE_STRUCTURES, key("fire_arena"));
        BiomeModifications.addFeature(BiomeSelectors.tag(BiomeTags.IS_DEEP_OCEAN),
                GenerationStep.Feature.SURFACE_STRUCTURES, key("water_arena"));
        BiomeModifications.addFeature(BiomeSelectors.tag(BiomeTags.IS_MOUNTAIN),
                GenerationStep.Feature.SURFACE_STRUCTURES, key("elemental_arena"));
    }
}
