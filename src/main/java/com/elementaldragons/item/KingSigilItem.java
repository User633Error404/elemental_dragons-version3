package com.elementaldragons.item;

import com.elementaldragons.ModEntities;
import com.elementaldragons.entity.KingDragonEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;

/** Sello de invocación de un rey dragón. Se usa sobre un bloque, al aire libre. */
public class KingSigilItem extends Item {
    private final int kind;

    public KingSigilItem(int kind, Settings settings) {
        super(settings);
        this.kind = kind;
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext ctx) {
        World world = ctx.getWorld();
        if (!(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;
        PlayerEntity player = ctx.getPlayer();
        BlockPos pos = ctx.getBlockPos().offset(ctx.getSide());

        if (sw.getDifficulty() == Difficulty.PEACEFUL) {
            if (player != null) player.sendMessage(Text.translatable("message.elemental_dragons.king_peaceful"), true);
            return ActionResult.FAIL;
        }
        if (!sw.isSkyVisible(pos)) {
            if (player != null) player.sendMessage(Text.translatable("message.elemental_dragons.king_needs_sky"), true);
            return ActionResult.FAIL;
        }
        if (!sw.getEntitiesByClass(KingDragonEntity.class, new Box(pos).expand(128), e -> e.isAlive()).isEmpty()) {
            if (player != null) player.sendMessage(Text.translatable("message.elemental_dragons.king_exists"), true);
            return ActionResult.FAIL;
        }

        KingDragonEntity king = ModEntities.KING_DRAGON.create(sw);
        if (king == null) return ActionResult.FAIL;
        king.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, sw.random.nextFloat() * 360f, 0f);
        king.setup(kind);
        king.setHome(pos);
        king.setDormant(true);
        sw.spawnEntity(king);
        king.awaken();

        sw.playSound(null, pos, SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 8f, 0.7f);
        sw.spawnParticles(ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 50, 1.5, 1.0, 1.5, 0.1);
        if (player != null && !player.getAbilities().creativeMode) ctx.getStack().decrement(1);
        return ActionResult.SUCCESS;
    }
}
