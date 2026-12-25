package com.elementaldragons;

import com.elementaldragons.entity.KingDragonEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * Campo de batalla de un rey dragón. Aplana y despeja un círculo de 22 bloques, lo decora según el rey
 * y deja al rey durmiendo en el centro, sobre su trono. Se centra en el chunk de origen para no salirse
 * de la zona de generación segura.
 */
public class KingArenaFeature extends Feature<DefaultFeatureConfig> {
    private static final int R = 22;
    private final int kind;

    public KingArenaFeature(int kind) {
        super(DefaultFeatureConfig.CODEC);
        this.kind = kind;
    }

    private static void put(StructureWorldAccess w, int x, int y, int z, BlockState s) {
        w.setBlockState(new BlockPos(x, y, z), s, Block.NOTIFY_LISTENERS);
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
        StructureWorldAccess w = ctx.getWorld();
        BlockPos o = ctx.getOrigin();
        int cx = (o.getX() & ~15) + 8, cz = (o.getZ() & ~15) + 8;
        int y0;
        if (kind == KingDragonEntity.WATER) {
            int floor = w.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, cx, cz);
            if (floor > w.getSeaLevel() - 8) return false;           // solo en mar profundo
            y0 = w.getSeaLevel() + 1;
        } else {
            y0 = Math.max(w.getSeaLevel() + 1, Math.min(w.getTopY(Heightmap.Type.WORLD_SURFACE_WG, cx, cz), 210));
        }

        BlockState air = Blocks.AIR.getDefaultState();
        BlockState foundation = kind == KingDragonEntity.FIRE ? Blocks.BLACKSTONE.getDefaultState()
                : kind == KingDragonEntity.WATER ? Blocks.PRISMARINE.getDefaultState() : Blocks.DEEPSLATE_BRICKS.getDefaultState();

        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz);
                if (r > R + 0.5) continue;
                int x = cx + dx, z = cz + dz;
                for (int y = y0 + 1; y <= y0 + 26; y++) put(w, x, y, z, air);
                int ground = kind == KingDragonEntity.WATER
                        ? w.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, x, z)
                        : w.getTopY(Heightmap.Type.WORLD_SURFACE_WG, x, z) - 1;
                int bottom = kind == KingDragonEntity.WATER ? y0 - (r < R - 4 ? 9 : 5) : Math.max(ground - 2, y0 - 18);
                for (int y = y0 - 1; y >= bottom; y--) put(w, x, y, z, foundation);
                put(w, x, y0, z, floorBlock(dx, dz, r));
            }
        }

        switch (kind) {
            case KingDragonEntity.FIRE -> fireDecor(w, cx, cz, y0);
            case KingDragonEntity.WATER -> waterDecor(w, cx, cz, y0);
            default -> elementalDecor(w, cx, cz, y0);
        }

        ServerWorld sw = w.toServerWorld();
        KingDragonEntity king = ModEntities.KING_DRAGON.create(sw);
        if (king != null) {
            king.refreshPositionAndAngles(cx + 0.5, y0 + 2, cz + 0.5, sw.random.nextFloat() * 360f, 0f);
            king.setup(kind);
            king.setHome(new BlockPos(cx, y0 + 1, cz));
            king.setDormant(true);
            w.spawnEntity(king);
        }
        return true;
    }

    // ------------------------------------------------------------------
    private BlockState floorBlock(int dx, int dz, double r) {
        boolean even = ((dx + dz) & 1) == 0;
        switch (kind) {
            case KingDragonEntity.FIRE:
                if (r >= 9 && r <= 10.2 && even) return Blocks.MAGMA_BLOCK.getDefaultState();
                if (r >= 20.5) return Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
                return (even ? Blocks.POLISHED_BLACKSTONE : Blocks.BLACKSTONE).getDefaultState();
            case KingDragonEntity.WATER:
                if (r >= 20.5) return Blocks.DARK_PRISMARINE.getDefaultState();
                if (r <= 3.2) return Blocks.DARK_PRISMARINE.getDefaultState();
                int v = Math.floorMod(dx * 3 + dz * 5, 7);
                return (v < 3 ? Blocks.PRISMARINE_BRICKS : v < 5 ? Blocks.PRISMARINE : Blocks.DARK_PRISMARINE).getDefaultState();
            default:
                if (r <= 2.6) return Blocks.CRYING_OBSIDIAN.getDefaultState();
                if (r <= 5.5) return (even ? Blocks.PURPUR_BLOCK : Blocks.PURPUR_PILLAR).getDefaultState();
                if (r <= 6.8) return Blocks.OBSIDIAN.getDefaultState();
                if (r >= 20.5) return Blocks.POLISHED_DEEPSLATE.getDefaultState();
                int sector = (int) (((Math.atan2(dz, dx) + Math.PI) / (2 * Math.PI)) * 3) % 3;
                if (sector == 0) return (even ? Blocks.RED_NETHER_BRICKS : Blocks.NETHERRACK).getDefaultState();
                if (sector == 1) return (even ? Blocks.PACKED_ICE : Blocks.BLUE_ICE).getDefaultState();
                return (even ? Blocks.CUT_COPPER : Blocks.AMETHYST_BLOCK).getDefaultState();
        }
    }

    private void column(StructureWorldAccess w, int x, int z, int from, int to, BlockState s) {
        for (int y = from; y <= to; y++) put(w, x, y, z, s);
    }

    private void throne(StructureWorldAccess w, int cx, int cz, int y0, BlockState base, BlockState core) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz);
                if (r <= 3.2) put(w, cx + dx, y0 + 1, cz + dz, r <= 1.6 ? core : base);
            }
        }
    }

    private void fireDecor(StructureWorldAccess w, int cx, int cz, int y0) {
        throne(w, cx, cz, y0, Blocks.OBSIDIAN.getDefaultState(), Blocks.CRYING_OBSIDIAN.getDefaultState());
        int[][] pools = {{13, 0}, {-13, 0}, {0, 13}, {0, -13}};
        for (int[] p : pools) {
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d <= 3.3) { put(w, cx + p[0] + dx, y0, cz + p[1] + dz, Blocks.LAVA.getDefaultState()); put(w, cx + p[0] + dx, y0 - 1, cz + p[1] + dz, Blocks.OBSIDIAN.getDefaultState()); }
                    else if (d <= 4.5) put(w, cx + p[0] + dx, y0, cz + p[1] + dz, Blocks.GILDED_BLACKSTONE.getDefaultState());
                }
            }
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int px = cx + (int) Math.round(Math.cos(a) * 19), pz = cz + (int) Math.round(Math.sin(a) * 19);
            column(w, px, pz, y0 + 1, y0 + 10, Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
            put(w, px, y0 + 11, pz, Blocks.CAMPFIRE.getDefaultState());
        }
    }

    private void waterDecor(StructureWorldAccess w, int cx, int cz, int y0) {
        throne(w, cx, cz, y0, Blocks.PRISMARINE_BRICKS.getDefaultState(), Blocks.SEA_LANTERN.getDefaultState());
        for (int dx = -11; dx <= 11; dx++) {
            for (int dz = -11; dz <= 11; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz);
                if (r >= 8 && r <= 10) put(w, cx + dx, y0, cz + dz, Blocks.WATER.getDefaultState());
            }
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int px = cx + (int) Math.round(Math.cos(a) * 19), pz = cz + (int) Math.round(Math.sin(a) * 19);
            int floor = w.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, px, pz);
            column(w, px, pz, floor, y0 + 9, Blocks.PRISMARINE_BRICKS.getDefaultState());
            put(w, px, y0 + 10, pz, Blocks.SEA_LANTERN.getDefaultState());
        }
        int[][] supports = {{12, 0}, {-12, 0}, {0, 12}, {0, -12}};
        for (int[] s : supports) {
            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    int x = cx + s[0] + dx, z = cz + s[1] + dz;
                    column(w, x, z, w.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, x, z), y0 - 1, Blocks.DARK_PRISMARINE.getDefaultState());
                }
            }
        }
    }

    private void elementalDecor(StructureWorldAccess w, int cx, int cz, int y0) {
        throne(w, cx, cz, y0, Blocks.PURPUR_BLOCK.getDefaultState(), Blocks.CRYING_OBSIDIAN.getDefaultState());
        double[] angles = {Math.PI / 2, Math.PI / 2 + 2 * Math.PI / 3, Math.PI / 2 + 4 * Math.PI / 3};
        for (int i = 0; i < 3; i++) {
            int px = cx + (int) Math.round(Math.cos(angles[i]) * 15), pz = cz + (int) Math.round(Math.sin(angles[i]) * 15);
            BlockState col = i == 0 ? Blocks.RED_NETHER_BRICKS.getDefaultState() : i == 1 ? Blocks.BLUE_ICE.getDefaultState() : Blocks.COPPER_BLOCK.getDefaultState();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) column(w, px + dx, pz + dz, y0 + 1, y0 + 2, col);
            column(w, px, pz, y0 + 3, y0 + 10, col);
            if (i == 0) { put(w, px, y0 + 11, pz, Blocks.NETHERRACK.getDefaultState()); put(w, px, y0 + 12, pz, Blocks.FIRE.getDefaultState()); }
            else if (i == 1) { put(w, px, y0 + 11, pz, Blocks.BLUE_ICE.getDefaultState()); put(w, px, y0 + 12, pz, Blocks.END_ROD.getDefaultState()); }
            else put(w, px, y0 + 11, pz, Blocks.LIGHTNING_ROD.getDefaultState());
        }
    }
}
