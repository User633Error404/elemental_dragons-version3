package com.elementaldragons;

import com.elementaldragons.entity.DragonEntity;
import com.elementaldragons.entity.KingDragonEntity;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnLocationTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.world.Heightmap;

public class ModEntities {
    public static final EntityType<DragonEntity> DRAGON = Registry.register(
            Registries.ENTITY_TYPE,
            ElementalDragons.id("dragon"),
            FabricEntityTypeBuilder.<DragonEntity>createMob()
                    .entityFactory(DragonEntity::new)
                    .spawnGroup(SpawnGroup.MONSTER)
                    .spawnRestriction(SpawnLocationTypes.UNRESTRICTED, Heightmap.Type.MOTION_BLOCKING, DragonEntity::canSpawnHere)
                    .dimensions(EntityDimensions.fixed(2.8f, 3.3f))
                    .trackRangeChunks(12)
                    .build());

    public static final EntityType<KingDragonEntity> KING_DRAGON = Registry.register(
            Registries.ENTITY_TYPE,
            ElementalDragons.id("king_dragon"),
            FabricEntityTypeBuilder.<KingDragonEntity>createMob()
                    .entityFactory(KingDragonEntity::new)
                    .spawnGroup(SpawnGroup.MONSTER)
                    .dimensions(EntityDimensions.fixed(2.8f, 3.3f))
                    .trackRangeChunks(16)
                    .build());

    public static void register() {
        FabricDefaultAttributeRegistry.register(DRAGON, DragonEntity.createDragonAttributes());
        FabricDefaultAttributeRegistry.register(KING_DRAGON, DragonEntity.createDragonAttributes());
        // Aparición natural: muy rara, en el Overworld.
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), SpawnGroup.MONSTER, DRAGON, 1, 1, 1);
    }
}
