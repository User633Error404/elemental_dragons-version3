package com.elementaldragons;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;

public class ArmorSets {
    /** Devuelve el tipo si la entidad lleva el set completo de un mismo dragón, o null. */
    public static DragonType wornSet(LivingEntity e) {
        DragonType found = null;
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!(e.getEquippedStack(s).getItem() instanceof DragonArmorItem a)) return null;
            if (found == null) found = a.type;
            else if (found != a.type) return null;
        }
        return found;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 20 != 0) return;
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                DragonType t = wornSet(p);
                if (t == null) continue;
                switch (t) {
                    case FIRE -> p.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 60, 0, true, false, true));
                    case ICE -> {
                        p.setFrozenTicks(0);
                        p.removeStatusEffect(StatusEffects.SLOWNESS);
                        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 60, 0, true, false, true));
                    }
                    case LIGHTNING -> p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 60, 0, true, false, true));
                }
            }
        });

        // Set eléctrico: inmune al rayo
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.isIn(DamageTypeTags.IS_LIGHTNING) && wornSet(entity) == DragonType.LIGHTNING));
    }
}
