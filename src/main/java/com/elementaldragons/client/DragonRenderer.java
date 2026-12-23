package com.elementaldragons.client;

import com.elementaldragons.entity.DragonEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class DragonRenderer extends GeoEntityRenderer<DragonEntity> {
    public DragonRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new DragonModel());
        this.shadowRadius = 1.8f;
        // Ojos, grietas de lava, venas eléctricas y cristales brillan en la oscuridad (texturas *_glowmask)
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void render(DragonEntity entity, float entityYaw, float partialTick, MatrixStack poseStack,
                       VertexConsumerProvider bufferSource, int packedLight) {
        float s = entity.getGrowthScale();
        this.shadowRadius = 1.8f * s;
        poseStack.push();
        poseStack.scale(s, s, s);
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        poseStack.pop();
    }
}
