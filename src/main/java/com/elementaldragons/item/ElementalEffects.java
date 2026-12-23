package com.elementaldragons.item;

import com.elementaldragons.DragonType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.world.ServerWorld;

/** Efectos de las espadas y hachas de acero de dragón al golpear. */
public final class ElementalEffects {
    private ElementalEffects() {}

    public static void onHit(DragonType type, LivingEntity target, LivingEntity attacker) {
        if (!(attacker.getWorld() instanceof ServerWorld sw)) return;
        switch (type) {
            case FIRE -> target.setOnFireFor(6);
            case ICE -> {
                target.setFrozenTicks(Math.min(target.getFrozenTicks() + 80, target.getMinFreezeDamageTicks() + 80));
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 1));
            }
            case LIGHTNING -> {
                if (attacker.getRandom().nextFloat() < 0.18f) {
                    LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(sw);
                    if (bolt != null) {
                        bolt.refreshPositionAfterTeleport(target.getPos());
                        sw.spawnEntity(bolt);
                    }
                }
            }
        }
    }
}
