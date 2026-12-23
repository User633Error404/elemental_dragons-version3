package com.elementaldragons.client;

import com.elementaldragons.ElementalDragons;
import com.elementaldragons.entity.DragonEntity;
import com.elementaldragons.entity.KingDragonEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

public class DragonModel extends GeoModel<DragonEntity> {
    @Override public Identifier getModelResource(DragonEntity e) { return ElementalDragons.id("geo/dragon.geo.json"); }

    private static final String[] KING_TEX = {"fire", "water", "elemental"};

    @Override public Identifier getTextureResource(DragonEntity e) {
        if (e instanceof KingDragonEntity k) {
            return ElementalDragons.id("textures/entity/dragon_king_" + KING_TEX[Math.floorMod(k.getKind(), 3)] + ".png");
        }
        return ElementalDragons.id("textures/entity/dragon_" + e.getDragonType().id + ".png");
    }

    @Override public Identifier getAnimationResource(DragonEntity e) { return ElementalDragons.id("animations/dragon.animation.json"); }

    @Override
    public void setCustomAnimations(DragonEntity dragon, long instanceId, AnimationState<DragonEntity> state) {
        super.setCustomAnimations(dragon, instanceId, state);

        // La corona solo la llevan los reyes
        var crown = getAnimationProcessor().getBone("crown");
        if (crown != null) crown.setHidden(!(dragon instanceof KingDragonEntity));

        // La silla solo se ve en dragones domados
        var saddle = getAnimationProcessor().getBone("saddle");
        if (saddle != null) saddle.setHidden(!dragon.isTamed());

        // La cabeza sigue la mirada (suavizada, sin pelear con el aliento)
        var head = getAnimationProcessor().getBone("head");
        var data = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (head != null && data != null && !dragon.isBreathing()) {
            float yaw = MathHelper.clamp(data.netHeadYaw(), -50f, 50f);
            float pitch = MathHelper.clamp(data.headPitch(), -40f, 40f);
            head.setRotX(head.getRotX() + (float) Math.toRadians(pitch) * 0.6f);
            head.setRotY(head.getRotY() + (float) Math.toRadians(yaw) * 0.6f);
        }
    }
}
