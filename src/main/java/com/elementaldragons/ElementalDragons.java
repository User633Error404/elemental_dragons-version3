package com.elementaldragons;

import com.elementaldragons.entity.DragonEntity;
import com.elementaldragons.network.CinematicPayload;
import com.elementaldragons.network.DragonInputPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public class ElementalDragons implements ModInitializer {
    public static final String MOD_ID = "elemental_dragons";

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(CinematicPayload.ID, CinematicPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(DragonInputPayload.ID, DragonInputPayload.CODEC);

        ModBlocks.register();
        ModItems.register();
        ModEntities.register();
        ModWorldgen.register();
        ArmorSets.register();

        // Teclas del jinete: subir / bajar / aliento
        ServerPlayNetworking.registerGlobalReceiver(DragonInputPayload.ID, (payload, ctx) -> {
            ServerPlayerEntity p = ctx.player();
            if (p.getVehicle() instanceof DragonEntity d && d.getControllingPassenger() == p) {
                d.inUp = payload.up();
                d.inDown = payload.down();
                d.inBreath = payload.breath();
            }
        });
    }
}
