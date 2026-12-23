package com.elementaldragons;

import com.elementaldragons.entity.DragonEntity;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Huevo de dragón. Hay que colocarlo en el entorno adecuado y esperar a que eclosione:
 * fuego -> cerca de fuego o lava; hielo -> cerca de nieve o hielo; electricidad -> bajo una tormenta al aire libre.
 * Al nacer, la cría se vincula al jugador más cercano.
 */
public class DragonEggBlock extends Block {
    public static final IntProperty STAGE = IntProperty.of("stage", 0, 4);
    private static final VoxelShape SHAPE = Block.createCuboidShape(2, 0, 2, 14, 15, 14);
    public final DragonType type;

    public DragonEggBlock(DragonType type, AbstractBlock.Settings settings) {
        super(settings);
        this.type = type;
        setDefaultState(getStateManager().getDefaultState().with(STAGE, 0));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(STAGE);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        world.scheduleBlockTick(pos, this, 100);
    }

    @Override
    public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        int stage = state.get(STAGE);
        if (suitable(world, pos) && random.nextFloat() < 0.5f) {
            if (stage >= 4) {
                hatch(world, pos);
                return;
            }
            world.setBlockState(pos, state.with(STAGE, stage + 1), Block.NOTIFY_ALL);
            world.playSound(null, pos, SoundEvents.BLOCK_STONE_BREAK, SoundCategory.BLOCKS, 0.8f, 0.6f + stage * 0.15f);
            world.spawnParticles(type.particle, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 6, 0.2, 0.3, 0.2, 0.02);
        }
        world.scheduleBlockTick(pos, this, 80 + random.nextInt(40));
    }

    private boolean suitable(ServerWorld world, BlockPos pos) {
        switch (type) {
            case FIRE -> {
                for (BlockPos p : BlockPos.iterate(pos.add(-2, -2, -2), pos.add(2, 2, 2))) {
                    var s = world.getBlockState(p);
                    if (s.isIn(BlockTags.FIRE) || s.isIn(BlockTags.CAMPFIRES) || s.isOf(Blocks.LAVA) || s.isOf(Blocks.MAGMA_BLOCK)) return true;
                }
                return false;
            }
            case ICE -> {
                for (BlockPos p : BlockPos.iterate(pos.add(-2, -2, -2), pos.add(2, 2, 2))) {
                    var s = world.getBlockState(p);
                    if (s.isOf(Blocks.SNOW_BLOCK) || s.isOf(Blocks.SNOW) || s.isOf(Blocks.ICE) || s.isOf(Blocks.PACKED_ICE)
                            || s.isOf(Blocks.BLUE_ICE) || s.isOf(Blocks.POWDER_SNOW)) return true;
                }
                return false;
            }
            default -> {
                return world.isThundering() && world.isSkyVisible(pos.up());
            }
        }
    }

    private void hatch(ServerWorld world, BlockPos pos) {
        DragonEntity d = ModEntities.DRAGON.create(world);
        if (d == null) return;
        d.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, world.random.nextFloat() * 360f, 0f);
        d.setDragonType(type);
        d.setGrowthTicks(0);
        PlayerEntity p = world.getClosestPlayer(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 16, false);
        if (p != null) {
            d.setOwner(p);
            p.sendMessage(Text.translatable("message.elemental_dragons.hatched"), true);
        }
        world.removeBlock(pos, false);
        world.spawnEntity(d);
        world.playSound(null, pos, SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.NEUTRAL, 1.2f, 1.8f);
        world.spawnParticles(ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0.05);
        world.spawnParticles(type.particle, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 30, 0.4, 0.4, 0.4, 0.08);
    }
}
