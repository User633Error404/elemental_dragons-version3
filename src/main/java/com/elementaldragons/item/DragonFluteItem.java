package com.elementaldragons.item;

import com.elementaldragons.entity.DragonEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/** Flauta de dragón: llama a todos tus dragones cercanos. */
public class DragonFluteItem extends Item {
    public DragonFluteItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world instanceof ServerWorld sw) {
            List<DragonEntity> mine = sw.getEntitiesByClass(DragonEntity.class, user.getBoundingBox().expand(96), d -> d.isOwner(user));
            for (DragonEntity d : mine) d.callTo(user);
            user.sendMessage(Text.translatable(mine.isEmpty() ? "message.elemental_dragons.flute_none" : "message.elemental_dragons.flute_ok", mine.size()), true);
            sw.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.PLAYERS, 1.5f, 1.4f);
        }
        user.getItemCooldownManager().set(this, 40);
        return TypedActionResult.success(stack, world.isClient);
    }
}
