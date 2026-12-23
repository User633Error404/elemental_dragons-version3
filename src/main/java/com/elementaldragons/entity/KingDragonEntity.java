package com.elementaldragons.entity;

import com.elementaldragons.DragonType;
import com.elementaldragons.ModItems;
import net.minecraft.entity.EntityData;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Los tres reyes dragón: Rey del Fuego, Rey del Agua y Rey Elemental.
 * Jefes gigantes con barra de vida, tres fases de combate, habilidades propias y cinemática de presentación.
 * No se pueden domar ni montar. Se invocan con su Sello.
 */
public class KingDragonEntity extends DragonEntity {
    public static final int FIRE = 0;
    public static final int WATER = 1;
    public static final int ELEMENTAL = 2;

    private static final TrackedData<Integer> KIND = DataTracker.registerData(KingDragonEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private final ServerBossBar bossBar = new ServerBossBar(Text.empty(), BossBar.Color.RED, BossBar.Style.PROGRESS);
    /** Meteoritos pendientes: x, y, z, cuenta atrás. */
    private final List<double[]> strikes = new ArrayList<>();
    private int phase = 1;
    private int abilityTimer = 160;
    private int elementTimer = 280;

    public KingDragonEntity(EntityType<? extends KingDragonEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 3000;
    }

    // =====================================================================
    //  Datos y configuración
    // =====================================================================
    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(KIND, 0);
    }

    public int getKind() { return dataTracker.get(KIND); }

    /** Configura el rey (tipo, nombre, atributos, barra). Llamar antes de añadirlo al mundo. */
    public void setup(int kind) {
        dataTracker.set(KIND, kind);
        setDragonType(kind == WATER ? DragonType.ICE : DragonType.FIRE);
        setGrowthTicks(ADULT_TICKS);
        applyKind(true);
    }

    private void applyKind(boolean fullHeal) {
        int k = getKind();
        bossBar.setColor(k == FIRE ? BossBar.Color.RED : k == WATER ? BossBar.Color.BLUE : BossBar.Color.PURPLE);
        Text name = Text.translatable("entity.elemental_dragons.king." + k);
        setCustomName(name);
        bossBar.setName(name);
        updateStageAttributes(fullHeal);
        setPersistent();
    }

    @Override
    protected void updateStageAttributes(boolean heal) {
        int k = getKind();
        set(EntityAttributes.GENERIC_MAX_HEALTH, k == ELEMENTAL ? 1400 : 900);
        set(EntityAttributes.GENERIC_ATTACK_DAMAGE, k == ELEMENTAL ? 30 : 24);
        set(EntityAttributes.GENERIC_ARMOR, 20);
        set(EntityAttributes.GENERIC_SCALE, 2.2);
        setHealth(heal ? getMaxHealth() : Math.min(getHealth(), getMaxHealth()));
    }

    @Override public float getGrowthScale() { return 2.2f; }
    @Override protected int cinematicCode() { return 3 + getKind(); }
    @Override protected boolean respectsArmorSet() { return false; }
    @Override public boolean isFireImmune() { return true; }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.isIn(DamageTypeTags.IS_FIRE) || source.isIn(DamageTypeTags.IS_FREEZING)
                || source.isIn(DamageTypeTags.IS_LIGHTNING) || source.isIn(DamageTypeTags.IS_EXPLOSION)) return true;
        return super.isInvulnerableTo(source);
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        return ActionResult.PASS;
    }

    @Override
    protected ParticleEffect breathParticle(DragonType t) {
        if (getKind() == WATER) return ParticleTypes.SPLASH;
        return super.breathParticle(t);
    }

    @Override
    protected void applyBreath(ServerWorld sw, LivingEntity e, DragonType t, float mult) {
        if (getKind() == WATER) {
            e.damage(getDamageSources().mobAttack(this), 6f * mult);
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 80, 2));
            Vec3d push = e.getPos().subtract(getPos()).normalize().multiply(0.35);
            e.addVelocity(push.x, 0.08, push.z);
            e.velocityModified = true;
        } else {
            super.applyBreath(sw, e, t, mult * 1.6f);
        }
    }

    @Override
    public EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason reason, @Nullable EntityData data) {
        EntityData d = super.initialize(world, difficulty, reason, data);
        setup(random.nextInt(3));
        return d;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("KingKind", getKind());
        nbt.putInt("KingPhase", phase);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        dataTracker.set(KIND, nbt.getInt("KingKind"));
        phase = Math.max(1, nbt.getInt("KingPhase"));
        applyKind(false);
        // /summon con NBT sin "Health": que nazca con la vida completa
        if (!nbt.contains("Health")) setHealth(getMaxHealth());
    }

    // ---- barra de jefe ----
    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bossBar.removePlayer(player);
    }

    // =====================================================================
    //  Combate por fases
    // =====================================================================
    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld sw)) return;
        bossBar.setPercent(getHealth() / getMaxHealth());

        int np = getHealth() > getMaxHealth() * 0.66f ? 1 : getHealth() > getMaxHealth() * 0.33f ? 2 : 3;
        if (np != phase) enterPhase(sw, np);
        tickStrikes(sw);

        LivingEntity t = getTarget();
        if (t == null || !t.isAlive()) return;
        if (!isFlying()) takeOff();
        if (getKind() == ELEMENTAL && --elementTimer <= 0) rotateElement(sw);
        if (--abilityTimer <= 0) {
            abilityTimer = Math.max(60, 190 - phase * 40);
            cast(sw, t);
        }
        if (getKind() == WATER && phase >= 3 && age % 120 == 0) whirlpool(sw);
    }

    private List<PlayerEntity> playersNear(ServerWorld sw, double r) {
        return sw.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(r), p -> p.isAlive() && !p.isSpectator());
    }

    private void enterPhase(ServerWorld sw, int np) {
        phase = np;
        triggerAnim("attack", "roar");
        sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 8f, 0.6f);
        sw.spawnParticles(ParticleTypes.POOF, getX(), getY() + getHeight() * 0.6, getZ(), 60, 3, 1.5, 3, 0.08);
        for (PlayerEntity p : playersNear(sw, 90)) {
            p.sendMessage(Text.translatable("message.elemental_dragons.king_phase." + np), true);
        }
    }

    private void cast(ServerWorld sw, LivingEntity t) {
        sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 5f, 1.1f);
        switch (getKind()) {
            case FIRE -> meteors(sw, t, 2 + phase * 2);
            case WATER -> {
                wave(sw);
                if (phase >= 2) storm(sw, t, phase);
            }
            default -> {
                switch (getDragonType()) {
                    case FIRE -> meteors(sw, t, 2 + phase * 2);
                    case ICE -> blizzard(sw);
                    case LIGHTNING -> storm(sw, t, phase + 2);
                }
            }
        }
    }

    private void rotateElement(ServerWorld sw) {
        elementTimer = 280;
        DragonType next = DragonType.values()[(getDragonType().ordinal() + 1) % 3];
        setDragonType(next);
        triggerAnim("attack", "roar");
        for (PlayerEntity p : playersNear(sw, 90)) {
            p.sendMessage(Text.translatable("message.elemental_dragons.king_element." + next.id), true);
        }
    }

    /** Lluvia de meteoritos: marcan el suelo y explotan unos segundos después. */
    private void meteors(ServerWorld sw, LivingEntity t, int n) {
        for (int i = 0; i < n; i++) {
            double x = t.getX() + (random.nextDouble() - 0.5) * 14;
            double z = t.getZ() + (random.nextDouble() - 0.5) * 14;
            if (i == 0) { x = t.getX(); z = t.getZ(); }
            double y = sw.getTopPosition(Heightmap.Type.MOTION_BLOCKING, BlockPos.ofFloored(x, t.getY(), z)).getY();
            strikes.add(new double[]{x, y, z, 30 + random.nextInt(25)});
        }
    }

    private void tickStrikes(ServerWorld sw) {
        Iterator<double[]> it = strikes.iterator();
        while (it.hasNext()) {
            double[] s = it.next();
            s[3]--;
            if (((int) s[3]) % 3 == 0) {
                sw.spawnParticles(ParticleTypes.FLAME, s[0], s[1] + 0.2, s[2], 6, 0.9, 0.05, 0.9, 0.01);
                sw.spawnParticles(ParticleTypes.LAVA, s[0], s[1] + s[3] * 0.9, s[2], 3, 0.3, 0.3, 0.3, 0.02);
            }
            if (s[3] <= 0) {
                sw.createExplosion(this, s[0], s[1], s[2], 3.2f, true, World.ExplosionSourceType.MOB);
                it.remove();
            }
        }
    }

    /** Ola: empuja y daña a todos los jugadores cercanos. */
    private void wave(ServerWorld sw) {
        for (PlayerEntity p : playersNear(sw, 24)) {
            double dx = p.getX() - getX(), dz = p.getZ() - getZ();
            double d = Math.max(1.0, Math.sqrt(dx * dx + dz * dz));
            p.addVelocity(dx / d * 1.6, 0.6, dz / d * 1.6);
            p.velocityModified = true;
            p.damage(getDamageSources().mobAttack(this), 8f + phase * 2f);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 1));
        }
        for (int i = 0; i < 72; i++) {
            double a = i * Math.PI / 36;
            for (int r = 4; r <= 24; r += 5) {
                sw.spawnParticles(ParticleTypes.SPLASH, getX() + Math.cos(a) * r, getY() + 0.5, getZ() + Math.sin(a) * r, 2, 0.2, 0.3, 0.2, 0.1);
            }
        }
    }

    /** Tormenta: rayos alrededor del objetivo y clima eléctrico. */
    private void storm(ServerWorld sw, LivingEntity t, int bolts) {
        if (!sw.isThundering()) sw.setWeather(0, 6000, true, true);
        for (int i = 0; i < bolts; i++) {
            LightningEntity b = EntityType.LIGHTNING_BOLT.create(sw);
            if (b == null) continue;
            double x = t.getX() + (random.nextDouble() - 0.5) * 12;
            double z = t.getZ() + (random.nextDouble() - 0.5) * 12;
            b.refreshPositionAfterTeleport(x, t.getY(), z);
            sw.spawnEntity(b);
        }
    }

    /** Ventisca: congela y ralentiza en un radio amplio. */
    private void blizzard(ServerWorld sw) {
        for (PlayerEntity p : playersNear(sw, 28)) {
            p.setFrozenTicks(p.getMinFreezeDamageTicks() + 100);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 160, 2));
            p.damage(getDamageSources().mobAttack(this), 6f + phase * 2f);
        }
        sw.spawnParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 2, getZ(), 400, 14, 6, 14, 0.15);
    }

    /** Remolino: arrastra a los jugadores hacia el rey. */
    private void whirlpool(ServerWorld sw) {
        for (PlayerEntity p : playersNear(sw, 32)) {
            Vec3d to = getPos().add(0, 2, 0).subtract(p.getPos());
            double d = Math.max(3.0, to.length());
            Vec3d pull = to.normalize().multiply(0.9);
            p.addVelocity(pull.x, 0.25, pull.z);
            p.velocityModified = true;
            if (d < 14) p.damage(getDamageSources().mobAttack(this), 6f);
        }
        for (int i = 0; i < 90; i++) {
            double a = i * 0.45, r = 5 + i * 0.22;
            sw.spawnParticles(ParticleTypes.BUBBLE, getX() + Math.cos(a) * r, getY() + 1, getZ() + Math.sin(a) * r, 1, 0.1, 0.4, 0.1, 0.05);
        }
    }

    // =====================================================================
    //  Botín
    // =====================================================================
    @Override
    protected void dropLoot(DamageSource source, boolean causedByPlayer) {
        super.dropLoot(source, causedByPlayer);
        int k = getKind();
        Item heart = k == FIRE ? ModItems.FIRE_KING_HEART : k == WATER ? ModItems.WATER_KING_HEART : ModItems.ELEMENTAL_KING_HEART;
        dropStack(new ItemStack(heart));
        for (DragonType t : DragonType.values()) {
            boolean mine = k == ELEMENTAL || (k == FIRE && t == DragonType.FIRE) || (k == WATER && t == DragonType.ICE);
            if (!mine) continue;
            dropStack(new ItemStack(ModItems.SKINS.get(t), 4 + random.nextInt(3)));
            dropStack(new ItemStack(ModItems.SCALES.get(t), 8 + random.nextInt(5)));
            dropStack(new ItemStack(ModItems.BLOODS.get(t), 2 + random.nextInt(3)));
            dropStack(new ItemStack(ModItems.EGGS.get(t)));
        }
        dropStack(new ItemStack(ModItems.DRAGON_BONE, 6 + random.nextInt(5)));
    }
}
