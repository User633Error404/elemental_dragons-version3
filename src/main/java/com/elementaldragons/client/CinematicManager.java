package com.elementaldragons.client;

import com.elementaldragons.DragonType;
import com.elementaldragons.network.CinematicPayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Cinemática: la cámara gira hacia el dragón, barras de cine y título con fundido. */
public class CinematicManager {
    private static int total = 160;
    private static final int[] KING_COLORS = {0xFF5A1A, 0x39B6FF, 0xC77DFF};
    private static int code = 0;
    private static int ticks = -1;
    private static int dragonId;
    private static DragonType type = DragonType.FIRE;

    public static void start(MinecraftClient mc, CinematicPayload p) {
        if (ticks >= 0) return;
        ticks = 0;
        dragonId = p.entityId();
        code = p.type();
        type = DragonType.byIndex(code);
        total = code >= 3 ? 230 : 160;
        mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 0.8f));
    }

    public static void tick(MinecraftClient mc) {
        if (ticks < 0) return;
        if (mc.player == null || mc.world == null || ++ticks > total) { ticks = -1; return; }
        Entity d = mc.world.getEntityById(dragonId);
        if (d == null || ticks > total - 25) return;
        Vec3d diff = d.getPos().add(0, d.getHeight() * 0.7, 0).subtract(mc.player.getEyePos());
        float yaw = (float) (MathHelper.atan2(diff.z, diff.x) * 57.29578) - 90f;
        float pitch = (float) -(MathHelper.atan2(diff.y, Math.sqrt(diff.x * diff.x + diff.z * diff.z)) * 57.29578);
        mc.player.setYaw(MathHelper.lerpAngleDegrees(0.12f, mc.player.getYaw(), yaw));
        mc.player.setPitch(MathHelper.lerp(0.12f, mc.player.getPitch(), pitch));
    }

    public static void render(DrawContext ctx, RenderTickCounter counter) {
        if (ticks < 0) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float t = Math.min(1f, (ticks + counter.getTickDelta(false)) / total);

        // Barras de cine
        float bar = Math.min(1f, Math.min(t / 0.1f, (1f - t) / 0.1f));
        int barH = (int) (h * 0.13f * bar);
        ctx.fill(0, 0, w, barH, 0xFF000000);
        ctx.fill(0, h - barH, w, h, 0xFF000000);

        // Título con fundido
        float a = fade(t, 0.20f, 0.32f, 0.80f, 0.92f);
        int alpha = (int) (a * 255);
        if (alpha < 8) return;
        String keyId = code >= 3 ? "king" + (code - 3) : type.id;
        int rgb = (code >= 3 ? KING_COLORS[Math.min(2, code - 3)] : type.color) & 0xFFFFFF;
        int col = (alpha << 24) | rgb;
        int white = (alpha << 24) | 0xFFFFFF;

        ctx.getMatrices().push();
        ctx.getMatrices().translate(w / 2f, h * 0.42f, 0);
        ctx.getMatrices().scale(3f, 3f, 1f);
        ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("title.elemental_dragons." + keyId), 0, 0, col);
        ctx.getMatrices().pop();

        ctx.getMatrices().push();
        ctx.getMatrices().translate(w / 2f, h * 0.42f + 34, 0);
        ctx.getMatrices().scale(1.4f, 1.4f, 1f);
        ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("subtitle.elemental_dragons." + keyId), 0, 0, white);
        ctx.getMatrices().pop();
    }

    private static float fade(float t, float inStart, float inEnd, float outStart, float outEnd) {
        if (t < inStart || t > outEnd) return 0f;
        if (t < inEnd) return (t - inStart) / (inEnd - inStart);
        if (t > outStart) return 1f - (t - outStart) / (outEnd - outStart);
        return 1f;
    }
}
