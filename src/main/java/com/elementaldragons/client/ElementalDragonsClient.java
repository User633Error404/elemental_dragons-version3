package com.elementaldragons.client;

import com.elementaldragons.ModEntities;
import com.elementaldragons.entity.DragonEntity;
import com.elementaldragons.network.CinematicPayload;
import com.elementaldragons.network.DragonInputPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.network.ClientPlayerEntity;
import org.lwjgl.glfw.GLFW;

public class ElementalDragonsClient implements ClientModInitializer {
    private static KeyBinding breathKey;
    private static boolean sentUp, sentDown, sentBreath;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.DRAGON, DragonRenderer::new);
        EntityRendererRegistry.register(ModEntities.KING_DRAGON, DragonRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(CinematicPayload.ID,
                (payload, ctx) -> CinematicManager.start(ctx.client(), payload));
        ClientTickEvents.END_CLIENT_TICK.register(CinematicManager::tick);
        HudRenderCallback.EVENT.register(CinematicManager::render);

        breathKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.elemental_dragons.breath", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.elemental_dragons"));
        ClientTickEvents.END_CLIENT_TICK.register(ElementalDragonsClient::tickRiderInput);
    }

    /** Lee las teclas del jinete: salto = subir, correr = bajar, R = aliento. */
    private static void tickRiderInput(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null) return;
        if (p.getVehicle() instanceof DragonEntity d && d.getControllingPassenger() == p) {
            boolean up = mc.options.jumpKey.isPressed();
            boolean down = mc.options.sprintKey.isPressed();
            boolean breath = breathKey.isPressed();
            d.inUp = up;
            d.inDown = down;
            d.inBreath = breath;
            if (up != sentUp || down != sentDown || breath != sentBreath) {
                ClientPlayNetworking.send(new DragonInputPayload(up, down, breath));
                sentUp = up;
                sentDown = down;
                sentBreath = breath;
            }
        } else if (sentUp || sentDown || sentBreath) {
            ClientPlayNetworking.send(new DragonInputPayload(false, false, false));
            sentUp = sentDown = sentBreath = false;
        }
    }
}
