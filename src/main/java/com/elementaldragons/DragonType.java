package com.elementaldragons;

import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;

public enum DragonType {
    FIRE("fire", ParticleTypes.FLAME, 0xFF7A1A),
    ICE("ice", ParticleTypes.SNOWFLAKE, 0x8FE3FF),
    LIGHTNING("lightning", ParticleTypes.ELECTRIC_SPARK, 0xFFE94D);

    public final String id;
    public final ParticleEffect particle;
    public final int color;

    DragonType(String id, ParticleEffect particle, int color) {
        this.id = id;
        this.particle = particle;
        this.color = color;
    }

    public static DragonType byIndex(int i) {
        DragonType[] v = values();
        return v[Math.floorMod(i, v.length)];
    }
}
