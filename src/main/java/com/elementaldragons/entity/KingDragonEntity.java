package com.elementaldragons.entity;

import com.elementaldragons.DragonType;
import com.elementaldragons.ModItems;
import com.elementaldragons.network.CinematicPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityData;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.goal.Goal;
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
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Los tres reyes dragón. Cada uno tiene un estilo de combate propio:
 *  - Pyrorax (fuego): berserker. Embiste, pisotea, barre con la cola y llama meteoritos.
 *  - Talassor (agua): controlador de zona. Mantiene la distancia, lanza géiseres, olas, burbujas, tormentas y remolinos.
 *  - Arcanus (elemental): mago-guerrero. Cambia de elemento y de forma de pelear; usa la embestida de Pyrorax,
 *    los géiseres de Talassor y sus propios rayos en cadena, ventiscas y nova.
 * Combaten en tierra. Solo alzan el vuelo al perder el 25 %, 50 % y 75 % de su vida: suben, lanzan su aliento y descienden.
 * Duermen en su arena hasta que alguien se acerca (cinemática de despertar).
 */
public class KingDragonEntity extends DragonEntity {
    public static final int FIRE = 0;
    public static final int WATER = 1;
    public static final int ELEMENTAL = 2;

    private static final TrackedData<Integer> KIND = DataTracker.registerData(KingDragonEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> DORMANT = DataTracker.registerData(KingDragonEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    // habilidades (índices de enfriamiento)
    private static final int CHARGE = 0, SLAM = 1, TAIL = 2, METEOR = 3, GEYSER = 4, WAVE = 5, WHIRL = 6, STORM = 7,
            BUBBLE = 8, CHAIN = 9, NOVA = 10, BLIZZARD = 11;
    // eventos retrasados
    private static final int EV_METEOR = 0, EV_RING = 1, EV_ERUPT = 2, EV_GEYSER = 3, EV_BOLT = 4, EV_NOVA = 5,
            EV_TAIL = 6, EV_CHARGE = 7, EV_PULL = 8, EV_BLIZZARD = 9;
    private static final float[] AIR_AT = {0.75f, 0.50f, 0.25f};

    private enum Air { NONE, ASCEND, BREATH, DESCEND }

    private final ServerBossBar bossBar = new ServerBossBar(Text.empty(), BossBar.Color.RED, BossBar.Style.PROGRESS);
    /** Eventos pendientes: {tipo, x, y, z, cuentaAtrás, a, b, c}. */
    private final List<double[]> events = new ArrayList<>();
    private final List<double[]> pending = new ArrayList<>();
    private final int[] cd = new int[12];
    private final Set<Integer> chargeHits = new HashSet<>();

    private Air air = Air.NONE;
    private int airTimer;
    private int airStage;
    private int awakenTicks;
    private int busy;
    private int stunTicks;
    private int globalCd = 80;
    private int chargeTicks;
    private Vec3d chargeDir = Vec3d.ZERO;
    private int elementTimer = 320;
    private BlockPos home;

    public KingDragonEntity(EntityType<? extends KingDragonEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 4000;
        goalSelector.add(0, new LockGoal(this));
        goalSelector.add(1, new HoldDistanceGoal(this));
    }

    // =====================================================================
    //  Datos y configuración
    // =====================================================================
    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(KIND, 0);
        builder.add(DORMANT, false);
    }

    public int getKind() { return dataTracker.get(KIND); }
    public boolean isDormant() { return dataTracker.get(DORMANT); }
    public void setDormant(boolean d) { dataTracker.set(DORMANT, d); }

    /** El rey dormido se muestra sentado/encogido hasta despertar. */
    @Override public boolean isSitting() { return isDormant(); }

    public void setHome(BlockPos p) {
        this.home = p;
        setPositionTarget(p, 30);
    }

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
        bossBar.setDarkenSky(true);
        Text name = Text.translatable("entity.elemental_dragons.king." + k);
        setCustomName(name);
        bossBar.setName(name);
        updateStageAttributes(fullHeal);
        setPersistent();
    }

    @Override
    protected void updateStageAttributes(boolean heal) {
        int k = getKind();
        set(EntityAttributes.GENERIC_MAX_HEALTH, k == ELEMENTAL ? 1600 : 1000);
        set(EntityAttributes.GENERIC_ATTACK_DAMAGE, k == FIRE ? 18 : k == WATER ? 14 : 20);
        set(EntityAttributes.GENERIC_ARMOR, 20);
        set(EntityAttributes.GENERIC_SCALE, 2.6);
        set(EntityAttributes.GENERIC_MOVEMENT_SPEED, k == FIRE ? 0.36 : k == WATER ? 0.30 : 0.33);
        set(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0);
        setHealth(heal ? getMaxHealth() : Math.min(getHealth(), getMaxHealth()));
    }

    @Override public float getGrowthScale() { return 2.6f; }
    @Override protected int cinematicCode() { return 3 + getKind(); }
    @Override protected boolean respectsArmorSet() { return false; }
    @Override protected boolean introducesItself() { return false; }
    @Override protected boolean allowsGroundBreath() { return false; }
    @Override protected boolean wandersFreely() { return false; }
    @Override public boolean isFireImmune() { return true; }
    @Override protected void tickFlight(ServerWorld sw) { /* el vuelo lo controla el rey */ }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (awakenTicks > 0) return true;
        if (source.isIn(DamageTypeTags.IS_FIRE) || source.isIn(DamageTypeTags.IS_FREEZING)
                || source.isIn(DamageTypeTags.IS_LIGHTNING) || source.isIn(DamageTypeTags.IS_EXPLOSION)) return true;
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (isDormant() && !getWorld().isClient) awaken();
        return super.damage(source, amount);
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
            e.damage(getDamageSources().mobAttack(this), 5f * mult);
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 80, 2));
            Vec3d push = e.getPos().subtract(getPos()).normalize().multiply(0.3);
            e.addVelocity(push.x, 0.06, push.z);
            e.velocityModified = true;
        } else {
            super.applyBreath(sw, e, t, mult);
        }
    }

    @Override
    public EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason reason, @Nullable EntityData data) {
        EntityData d = super.initialize(world, difficulty, reason, data);
        setup(random.nextInt(3));
        setHome(getBlockPos());
        setDormant(true);
        return d;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("KingKind", getKind());
        nbt.putBoolean("Dormant", isDormant());
        nbt.putInt("AirStage", airStage);
        if (home != null) {
            nbt.putInt("HomeX", home.getX());
            nbt.putInt("HomeY", home.getY());
            nbt.putInt("HomeZ", home.getZ());
        }
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        dataTracker.set(KIND, nbt.getInt("KingKind"));
        dataTracker.set(DORMANT, nbt.getBoolean("Dormant"));
        airStage = nbt.getInt("AirStage");
        if (nbt.contains("HomeX")) setHome(new BlockPos(nbt.getInt("HomeX"), nbt.getInt("HomeY"), nbt.getInt("HomeZ")));
        applyKind(false);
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
    //  Despertar
    // =====================================================================
    public void awaken() {
        if (!(getWorld() instanceof ServerWorld sw) || !isDormant()) return;
        setDormant(false);
        awakenTicks = 90;
        triggerAnim("attack", "awaken");
        sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 10f, 0.55f);
        sw.spawnParticles(ParticleTypes.POOF, getX(), getY() + 1, getZ(), 80, 4, 1.5, 4, 0.1);
        for (ServerPlayerEntity p : sw.getPlayers(pl -> pl.squaredDistanceTo(this) < 90 * 90 && !pl.isSpectator())) {
            ServerPlayNetworking.send(p, new CinematicPayload(getId(), cinematicCode()));
        }
    }

    private void checkWake(ServerWorld sw) {
        for (PlayerEntity p : sw.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(34), x -> x.isAlive() && !x.isSpectator())) {
            if (p.squaredDistanceTo(this) < 34 * 34) { awaken(); return; }
        }
    }

    // =====================================================================
    //  Bucle principal
    // =====================================================================
    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld sw)) return;
        if (home == null) setHome(getBlockPos());
        aura(sw);

        if (isDormant()) {
            bossBar.setVisible(false);
            if (age % 10 == 0) checkWake(sw);
            return;
        }
        bossBar.setVisible(true);
        bossBar.setPercent(getHealth() / getMaxHealth());

        if (awakenTicks > 0) {
            awakenTicks--;
            freeze();
            return;
        }

        tickEvents(sw);
        for (int i = 0; i < cd.length; i++) if (cd[i] > 0) cd[i]--;
        if (globalCd > 0) globalCd--;

        LivingEntity t = getTarget();
        if (t != null && !t.isAlive()) t = null;

        if (air != Air.NONE) { tickAir(sw, t); return; }
        if (busy > 0) { busy--; freeze(); if (t != null) faceTowards(t.getPos(), 12f); return; }
        if (stunTicks > 0) { stunTicks--; freeze(); return; }
        if (chargeTicks > 0) { tickCharge(sw); return; }

        if (airStage < 3 && getHealth() <= getMaxHealth() * AIR_AT[airStage]) { startAir(sw); return; }
        if (t == null) return;

        if (getKind() == ELEMENTAL && --elementTimer <= 0) rotateElement(sw);
        if (globalCd <= 0) chooseAbility(sw, t, Math.sqrt(squaredDistanceTo(t)));
    }

    /** Quieto en el sitio (mantiene la gravedad). */
    private void freeze() {
        getNavigation().stop();
        setVelocity(0, getVelocity().y, 0);
    }

    private void faceTowards(Vec3d p, float step) {
        double dx = p.x - getX(), dz = p.z - getZ();
        float want = (float) (MathHelper.atan2(dz, dx) * 57.29578) - 90f;
        float y = getYaw() + MathHelper.clamp(MathHelper.wrapDegrees(want - getYaw()), -step, step);
        setYaw(y);
        this.bodyYaw = y;
        this.headYaw = y;
    }

    private boolean ready(int id) { return cd[id] <= 0; }

    private void use(int id, int cooldown, int gap) {
        cd[id] = cooldown;
        globalCd = gap;
    }

    private List<PlayerEntity> playersNear(ServerWorld sw, double r) {
        return sw.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(r), p -> p.isAlive() && !p.isSpectator());
    }

    private List<PlayerEntity> playersAround(ServerWorld sw, double x, double y, double z, double r) {
        return sw.getEntitiesByClass(PlayerEntity.class, new net.minecraft.util.math.Box(x - r, y - r, z - r, x + r, y + r, z + r),
                p -> p.isAlive() && !p.isSpectator());
    }

    private void aura(ServerWorld sw) {
        if (age % 3 != 0) return;
        int k = getKind();
        double w = getWidth() * 0.45, h = getHeight() * 0.5;
        int n = isDormant() ? 1 : 3;
        if (k == FIRE) {
            sw.spawnParticles(ParticleTypes.FLAME, getX(), getY() + h, getZ(), n, w, h, w, 0.01);
            sw.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + h * 1.6, getZ(), 1, w, h * 0.3, w, 0.01);
        } else if (k == WATER) {
            sw.spawnParticles(ParticleTypes.FALLING_WATER, getX(), getY() + h * 1.7, getZ(), n * 2, w, h * 0.4, w, 0.0);
            sw.spawnParticles(ParticleTypes.BUBBLE_POP, getX(), getY() + h, getZ(), n, w, h, w, 0.01);
        } else {
            ParticleEffect e = switch (getDragonType()) {
                case FIRE -> ParticleTypes.FLAME;
                case ICE -> ParticleTypes.SNOWFLAKE;
                case LIGHTNING -> ParticleTypes.ELECTRIC_SPARK;
            };
            sw.spawnParticles(e, getX(), getY() + h, getZ(), n * 2, w, h, w, 0.02);
        }
    }

    // =====================================================================
    //  Elección de habilidades
    // =====================================================================
    private void chooseAbility(ServerWorld sw, LivingEntity t, double dist) {
        float haste = airStage >= 2 ? 0.65f : 1f;
        switch (getKind()) {
            case FIRE -> {
                // Berserker: siempre encima del objetivo.
                if (dist < 11 && ready(TAIL)) { tailWhip(); use(TAIL, (int) (110 * haste), 30); }
                else if (dist < 14 && ready(SLAM)) { slam(t); use(SLAM, (int) (190 * haste), 40); }
                else if (dist > 9 && ready(CHARGE)) { charge(t); use(CHARGE, (int) (220 * haste), 30); }
                else if (airStage >= 1 && dist > 10 && ready(METEOR)) { meteors(sw, t, 3 + airStage * 2); use(METEOR, (int) (260 * haste), 50); }
            }
            case WATER -> {
                // Controlador: mantiene la distancia y llena la arena de peligros.
                if (dist < 13 && ready(WAVE)) { wave(); use(WAVE, (int) (140 * haste), 30); }
                else if (ready(GEYSER)) { geysers(sw, DragonType.FIRE, 3 + airStage * 2); use(GEYSER, (int) (160 * haste), 35); }
                else if (dist < 28 && ready(BUBBLE)) { bubblePrison(sw); use(BUBBLE, (int) (300 * haste), 45); }
                else if (airStage >= 1 && ready(STORM)) { storm(sw, t, 2 + airStage * 2); use(STORM, (int) (300 * haste), 50); }
                else if (airStage >= 2 && ready(WHIRL)) { whirlpool(); use(WHIRL, (int) (380 * haste), 60); }
            }
            default -> {
                // Mago-guerrero: su estilo depende del elemento actual.
                switch (getDragonType()) {
                    case FIRE -> {
                        if (dist < 11 && ready(TAIL)) { tailWhip(); use(TAIL, (int) (120 * haste), 30); }
                        else if (dist > 9 && ready(CHARGE)) { charge(t); use(CHARGE, (int) (230 * haste), 30); }
                        else if (dist < 14 && ready(SLAM)) { slam(t); use(SLAM, (int) (210 * haste), 40); }
                    }
                    case ICE -> {
                        if (ready(GEYSER)) { geysers(sw, DragonType.ICE, 3 + airStage * 2); use(GEYSER, (int) (150 * haste), 35); }
                        else if (ready(BLIZZARD)) { blizzard(); use(BLIZZARD, (int) (280 * haste), 50); }
                    }
                    case LIGHTNING -> {
                        if (ready(CHAIN)) { chainLightning(sw); use(CHAIN, (int) (110 * haste), 25); }
                        else if (dist < 18 && ready(NOVA)) { nova(); use(NOVA, (int) (260 * haste), 55); }
                        else if (airStage >= 1 && ready(STORM)) { storm(sw, t, 3 + airStage); use(STORM, (int) (300 * haste), 50); }
                    }
                }
            }
        }
    }

    private void rotateElement(ServerWorld sw) {
        elementTimer = 320;
        DragonType next = DragonType.values()[(getDragonType().ordinal() + 1) % 3];
        setDragonType(next);
        busy = 20;
        triggerAnim("attack", "cast");
        sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 6f, 1.4f);
        for (PlayerEntity p : playersNear(sw, 90)) {
            p.sendMessage(Text.translatable("message.elemental_dragons.king_element." + next.id), true);
        }
    }

    // =====================================================================
    //  Habilidades (cada una se anuncia con una animación y una señal en el suelo)
    // =====================================================================
    private void ev(int type, double x, double y, double z, int delay, double a, double b, double c) {
        events.add(new double[]{type, x, y, z, delay, a, b, c});
    }

    private double groundY(ServerWorld sw, double x, double z, double fallback) {
        return sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(x), MathHelper.floor(z));
    }

    /** Embestida: cargada, carrera en línea recta que arrolla y deja el suelo ardiendo. */
    private void charge(LivingEntity t) {
        busy = 20;
        triggerAnim("attack", "charge");
        ev(EV_CHARGE, 0, 0, 0, 20, 0, 0, 0);
    }

    private void startCharge() {
        LivingEntity t = getTarget();
        Vec3d to = t != null ? t.getPos().subtract(getPos()) : getRotationVector();
        Vec3d d = new Vec3d(to.x, 0, to.z);
        chargeDir = d.lengthSquared() < 1e-4 ? Vec3d.fromPolar(0, getYaw()) : d.normalize();
        chargeTicks = 30;
        chargeHits.clear();
    }

    private void tickCharge(ServerWorld sw) {
        chargeTicks--;
        double speed = getKind() == ELEMENTAL ? 1.05 : 1.2;
        setVelocity(chargeDir.x * speed, getVelocity().y, chargeDir.z * speed);
        faceTowards(getPos().add(chargeDir), 30f);
        ParticleEffect trail = getKind() == FIRE || getDragonType() == DragonType.FIRE ? ParticleTypes.FLAME : ParticleTypes.CLOUD;
        sw.spawnParticles(trail, getX(), getY() + 0.3, getZ(), 8, getWidth() * 0.4, 0.2, getWidth() * 0.4, 0.02);
        for (PlayerEntity p : playersNear(sw, 3)) {
            double dx = p.getX() - getX(), dz = p.getZ() - getZ();
            if (dx * dx + dz * dz < 5.5 * 5.5 && chargeHits.add(p.getId())) {
                p.damage(getDamageSources().mobAttack(this), 16f);
                p.addVelocity(chargeDir.x * 1.6, 0.7, chargeDir.z * 1.6);
                p.velocityModified = true;
                if (getKind() == FIRE || getDragonType() == DragonType.FIRE) p.setOnFireFor(6);
            }
        }
        if (age % 3 == 0 && sw.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_MOB_GRIEFING) && (getKind() == FIRE || getDragonType() == DragonType.FIRE)) {
            BlockPos bp = getBlockPos();
            if (sw.getBlockState(bp).isAir() && Blocks.FIRE.getDefaultState().canPlaceAt(sw, bp)) sw.setBlockState(bp, Blocks.FIRE.getDefaultState());
        }
        if (chargeTicks <= 0 || horizontalCollision) {
            chargeTicks = 0;
            stunTicks = 28;                       // se ve vulnerable al terminar
            sw.spawnParticles(ParticleTypes.POOF, getX() + chargeDir.x * 3, getY() + 1, getZ() + chargeDir.z * 3, 30, 1.5, 1, 1.5, 0.1);
        }
    }

    /** Pisotón: onda expansiva por el suelo y erupciones señaladas. */
    private void slam(LivingEntity t) {
        busy = 24;
        triggerAnim("attack", "slam");
        ev(EV_RING, getX(), getY(), getZ(), 22, 2, 19, 14 + airStage * 2);
        int n = 3 + airStage * 2;
        for (int i = 0; i < n; i++) {
            double x = t.getX() + (random.nextDouble() - 0.5) * 12, z = t.getZ() + (random.nextDouble() - 0.5) * 12;
            if (i == 0) { x = t.getX(); z = t.getZ(); }
            ev(EV_ERUPT, x, t.getY(), z, 38 + random.nextInt(20), 0, 0, 12);
        }
    }

    private void tailWhip() {
        busy = 22;
        triggerAnim("attack", "tailwhip");
        ev(EV_TAIL, getX(), getY(), getZ(), 15, 0, 0, 12);
    }

    private void meteors(ServerWorld sw, LivingEntity t, int n) {
        busy = 24;
        triggerAnim("attack", "cast");
        for (int i = 0; i < n; i++) {
            double x = t.getX() + (random.nextDouble() - 0.5) * 16, z = t.getZ() + (random.nextDouble() - 0.5) * 16;
            if (i == 0) { x = t.getX(); z = t.getZ(); }
            ev(EV_METEOR, x, groundY(sw, x, z, t.getY()), z, 30 + random.nextInt(30), 0, 0, 0);
        }
    }

    private void wave() {
        busy = 20;
        triggerAnim("attack", "slam");
        ev(EV_RING, getX(), getY(), getZ(), 18, 2, 24, 8 + airStage * 2);
    }

    private void geysers(ServerWorld sw, DragonType flavor, int n) {
        busy = 24;
        triggerAnim("attack", "cast");
        List<PlayerEntity> ps = playersNear(sw, 40);
        for (int i = 0; i < n; i++) {
            double x, z;
            if (!ps.isEmpty()) {
                PlayerEntity p = ps.get(random.nextInt(ps.size()));
                x = p.getX() + (random.nextDouble() - 0.5) * (i == 0 ? 0.5 : 8);
                z = p.getZ() + (random.nextDouble() - 0.5) * (i == 0 ? 0.5 : 8);
            } else {
                x = getX() + (random.nextDouble() - 0.5) * 20;
                z = getZ() + (random.nextDouble() - 0.5) * 20;
            }
            ev(EV_GEYSER, x, groundY(sw, x, z, getY()), z, 32 + random.nextInt(12), flavor.ordinal(), 0, 9);
        }
    }

    /** Prisión de burbujas: eleva a los jugadores cercanos y los suelta. */
    private void bubblePrison(ServerWorld sw) {
        busy = 22;
        triggerAnim("attack", "cast");
        for (PlayerEntity p : playersNear(sw, 30)) {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.LEVITATION, 34, 2));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 90, 1));
            sw.spawnParticles(ParticleTypes.BUBBLE, p.getX(), p.getY() + 1, p.getZ(), 40, 0.6, 1.0, 0.6, 0.05);
        }
    }

    private void storm(ServerWorld sw, LivingEntity t, int bolts) {
        busy = 24;
        triggerAnim("attack", "cast");
        if (!sw.isThundering()) sw.setWeather(0, 6000, true, true);
        for (int i = 0; i < bolts; i++) {
            double x = t.getX() + (random.nextDouble() - 0.5) * 14, z = t.getZ() + (random.nextDouble() - 0.5) * 14;
            if (i == 0) { x = t.getX(); z = t.getZ(); }
            ev(EV_BOLT, x, groundY(sw, x, z, t.getY()), z, 28 + random.nextInt(16), 0, 0, 0);
        }
    }

    private void whirlpool() {
        busy = 20;
        triggerAnim("attack", "cast");
        ev(EV_PULL, getX(), getY(), getZ(), 20, 70, 0, 0);
    }

    private void blizzard() {
        busy = 22;
        triggerAnim("attack", "cast");
        ev(EV_BLIZZARD, getX(), getY(), getZ(), 30, 0, 0, 0);
    }

    private void nova() {
        busy = 40;
        triggerAnim("attack", "cast");
        ev(EV_NOVA, getX(), getY(), getZ(), 40, 0, 0, 0);
    }

    /** Rayos en cadena: salta de jugador en jugador. */
    private void chainLightning(ServerWorld sw) {
        busy = 16;
        triggerAnim("attack", "cast");
        List<PlayerEntity> ps = new ArrayList<>(playersNear(sw, 36));
        Vec3d from = breathOrigin();
        int hops = 0;
        while (!ps.isEmpty() && hops < 5) {
            final Vec3d f = from;
            ps.sort((a, b) -> Double.compare(a.squaredDistanceTo(f), b.squaredDistanceTo(f)));
            PlayerEntity p = ps.remove(0);
            Vec3d to = p.getPos().add(0, p.getHeight() * 0.5, 0);
            int steps = (int) Math.max(4, to.distanceTo(from) * 2);
            for (int i = 0; i <= steps; i++) {
                Vec3d q = from.lerp(to, i / (double) steps);
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, q.x + (random.nextDouble() - 0.5) * 0.6, q.y + (random.nextDouble() - 0.5) * 0.6,
                        q.z + (random.nextDouble() - 0.5) * 0.6, 1, 0, 0, 0, 0);
            }
            p.damage(getDamageSources().mobAttack(this), 9f + hops);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 1));
            from = to;
            hops++;
        }
    }

    // =====================================================================
    //  Eventos retrasados
    // =====================================================================
    private void tickEvents(ServerWorld sw) {
        for (Iterator<double[]> it = events.iterator(); it.hasNext(); ) {
            double[] e = it.next();
            telegraph(sw, e);
            if (--e[4] > 0) continue;
            it.remove();
            fire(sw, e);
        }
        events.addAll(pending);
        pending.clear();
    }

    private void telegraph(ServerWorld sw, double[] e) {
        if (((int) e[4]) % 3 != 0) return;
        int type = (int) e[0];
        switch (type) {
            case EV_METEOR -> {
                sw.spawnParticles(ParticleTypes.FLAME, e[1], e[2] + 0.2, e[3], 6, 0.9, 0.05, 0.9, 0.01);
                sw.spawnParticles(ParticleTypes.LAVA, e[1], e[2] + e[4] * 0.9, e[3], 3, 0.3, 0.3, 0.3, 0.02);
            }
            case EV_ERUPT -> sw.spawnParticles(ParticleTypes.FLAME, e[1], e[2] + 0.2, e[3], 8, 1.0, 0.05, 1.0, 0.02);
            case EV_GEYSER -> {
                ParticleEffect p = e[5] == DragonType.ICE.ordinal() ? ParticleTypes.SNOWFLAKE : ParticleTypes.BUBBLE;
                sw.spawnParticles(p, e[1], e[2] + 0.3, e[3], 10, 0.9, 0.1, 0.9, 0.02);
            }
            case EV_BOLT -> sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, e[1], e[2] + 0.5, e[3], 10, 0.9, 0.6, 0.9, 0.05);
            case EV_NOVA -> {
                double r = 15 * (1 - e[4] / 40.0);
                for (int i = 0; i < 36; i++) {
                    double a = i * Math.PI / 18;
                    sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, e[1] + Math.cos(a) * r, e[2] + 0.3, e[3] + Math.sin(a) * r, 1, 0, 0, 0, 0);
                }
            }
            case EV_BLIZZARD -> sw.spawnParticles(ParticleTypes.SNOWFLAKE, e[1], e[2] + 2, e[3], 120, 12, 4, 12, 0.1);
            default -> { }
        }
    }

    private void fire(ServerWorld sw, double[] e) {
        int type = (int) e[0];
        double x = e[1], y = e[2], z = e[3];
        switch (type) {
            case EV_METEOR -> sw.createExplosion(this, x, y, z, 3.0f, true, World.ExplosionSourceType.MOB);
            case EV_RING -> ring(sw, x, y, z, e[5], e[6], (float) e[7]);
            case EV_ERUPT -> {
                sw.spawnParticles(ParticleTypes.LAVA, x, y + 1, z, 30, 0.6, 1.5, 0.6, 0.2);
                sw.spawnParticles(ParticleTypes.FLAME, x, y + 1, z, 50, 0.7, 2.5, 0.7, 0.08);
                for (PlayerEntity p : playersAround(sw, x, y, z, 6)) {
                    double dx = p.getX() - x, dz = p.getZ() - z;
                    if (dx * dx + dz * dz < 2.9 * 2.9 && Math.abs(p.getY() - y) < 5) {
                        p.damage(getDamageSources().mobAttack(this), (float) e[7]);
                        p.addVelocity(0, 1.3, 0);
                        p.velocityModified = true;
                        p.setOnFireFor(5);
                    }
                }
            }
            case EV_GEYSER -> {
                boolean ice = e[5] == DragonType.ICE.ordinal();
                ParticleEffect pe = ice ? ParticleTypes.SNOWFLAKE : ParticleTypes.SPLASH;
                sw.spawnParticles(pe, x, y + 1, z, 80, 0.5, 3.0, 0.5, 0.15);
                for (PlayerEntity p : playersAround(sw, x, y, z, 6)) {
                    double dx = p.getX() - x, dz = p.getZ() - z;
                    if (dx * dx + dz * dz < 2.7 * 2.7 && Math.abs(p.getY() - y) < 5) {
                        p.damage(getDamageSources().mobAttack(this), (float) e[7]);
                        p.addVelocity(0, 1.5, 0);
                        p.velocityModified = true;
                        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 70, ice ? 2 : 1));
                        if (ice) p.setFrozenTicks(p.getMinFreezeDamageTicks() + 60);
                    }
                }
            }
            case EV_BOLT -> {
                LightningEntity b = EntityType.LIGHTNING_BOLT.create(sw);
                if (b != null) {
                    b.refreshPositionAfterTeleport(x, y, z);
                    sw.spawnEntity(b);
                }
            }
            case EV_NOVA -> {
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, x, y + 1, z, 300, 6, 2, 6, 0.4);
                for (PlayerEntity p : playersAround(sw, x, y, z, 16)) {
                    double d = Math.sqrt(p.squaredDistanceTo(x, y, z));
                    if (d > 15) continue;
                    p.damage(getDamageSources().mobAttack(this), (float) Math.max(7, 24 - d * 1.0));
                    Vec3d push = p.getPos().subtract(x, y, z).normalize();
                    p.addVelocity(push.x * 1.8, 0.8, push.z * 1.8);
                    p.velocityModified = true;
                }
            }
            case EV_TAIL -> {
                sw.spawnParticles(ParticleTypes.POOF, x, y + 1, z, 60, 6, 0.6, 6, 0.15);
                for (PlayerEntity p : playersAround(sw, x, y, z, 13)) {
                    double dx = p.getX() - x, dz = p.getZ() - z, d = Math.max(1, Math.sqrt(dx * dx + dz * dz));
                    if (d > 12) continue;
                    p.damage(getDamageSources().mobAttack(this), (float) e[7]);
                    p.addVelocity(dx / d * 1.5, 0.4, dz / d * 1.5);
                    p.velocityModified = true;
                }
            }
            case EV_CHARGE -> startCharge();
            case EV_PULL -> {
                for (PlayerEntity p : playersNear(sw, 34)) {
                    Vec3d to = getPos().add(0, 2, 0).subtract(p.getPos());
                    double d = Math.max(3.0, to.length());
                    Vec3d pull = to.normalize().multiply(0.55);
                    p.addVelocity(pull.x, 0.12, pull.z);
                    p.velocityModified = true;
                    if (d < 14 && ((int) e[5]) % 10 == 0) p.damage(getDamageSources().mobAttack(this), 4f);
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 20, 1));
                }
                for (int i = 0; i < 40; i++) {
                    double a = i * 0.5 + e[5] * 0.3, r = 4 + i * 0.5;
                    sw.spawnParticles(ParticleTypes.BUBBLE, x + Math.cos(a) * r, y + 1, z + Math.sin(a) * r, 1, 0.1, 0.4, 0.1, 0.05);
                }
                if (e[5] > 1) pending.add(new double[]{EV_PULL, x, y, z, 1, e[5] - 1, 0, 0});
            }
            case EV_BLIZZARD -> {
                for (PlayerEntity p : playersNear(sw, 30)) {
                    p.setFrozenTicks(p.getMinFreezeDamageTicks() + 120);
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 160, 2));
                    p.damage(getDamageSources().mobAttack(this), 7f + airStage * 2f);
                }
                sw.spawnParticles(ParticleTypes.SNOWFLAKE, x, y + 2, z, 500, 14, 6, 14, 0.15);
            }
            default -> { }
        }
    }

    /** Onda circular que se expande desde el centro. */
    private void ring(ServerWorld sw, double x, double y, double z, double r, double max, float dmg) {
        boolean water = getKind() == WATER || (getKind() == ELEMENTAL && getDragonType() == DragonType.ICE);
        boolean fireish = getKind() == FIRE || (getKind() == ELEMENTAL && getDragonType() == DragonType.FIRE);
        ParticleEffect pe = water ? ParticleTypes.SPLASH : fireish ? ParticleTypes.FLAME : ParticleTypes.ELECTRIC_SPARK;
        int pts = (int) Math.max(16, r * 6);
        for (int i = 0; i < pts; i++) {
            double a = i * 2 * Math.PI / pts;
            sw.spawnParticles(pe, x + Math.cos(a) * r, y + 0.3, z + Math.sin(a) * r, 1, 0.1, 0.15, 0.1, 0.03);
        }
        for (PlayerEntity p : playersAround(sw, x, y, z, r + 3)) {
            double dx = p.getX() - x, dz = p.getZ() - z, d = Math.sqrt(dx * dx + dz * dz);
            if (Math.abs(d - r) < 1.0 && p.getY() - y < 2.8 && p.getY() - y > -3) {
                p.damage(getDamageSources().mobAttack(this), dmg);
                double nx = d < 0.1 ? 0 : dx / d, nz = d < 0.1 ? 0 : dz / d;
                p.addVelocity(nx * (water ? 1.7 : 0.7), water ? 0.45 : 0.95, nz * (water ? 1.7 : 0.7));
                p.velocityModified = true;
                if (fireish) p.setOnFireFor(4);
                if (water) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 80, 1));
            }
        }
        if (r + 1.1 <= max) pending.add(new double[]{EV_RING, x, y, z, 1, r + 1.1, max, dmg});
    }

    // =====================================================================
    //  Fases aéreas (al perder el 25 % de la vida): ascenso, aliento, descenso
    // =====================================================================
    private void startAir(ServerWorld sw) {
        airStage++;
        air = Air.ASCEND;
        airTimer = 0;
        events.clear();
        pending.clear();
        chargeTicks = 0;
        busy = 0;
        triggerAnim("attack", "roar");
        sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 10f, 0.6f);
        for (PlayerEntity p : playersNear(sw, 90)) {
            p.sendMessage(Text.translatable("message.elemental_dragons.king_air." + airStage), true);
        }
        takeOff();
    }

    private Vec3d homeCenter() {
        return Vec3d.ofBottomCenter(home == null ? getBlockPos() : home);
    }

    /** Mueve al rey con aceleración suave hacia un punto. */
    private void steer(Vec3d to, double ease, double maxSpeed) {
        Vec3d d = to.subtract(getPos());
        Vec3d want = d.lengthSquared() < 0.01 ? Vec3d.ZERO : d.normalize().multiply(Math.min(maxSpeed, d.length() * 0.15));
        Vec3d cur = getVelocity().multiply(1.0989);          // compensa la fricción del tick anterior
        setVelocity(cur.lerp(want, ease));
    }

    private void tickAir(ServerWorld sw, @Nullable LivingEntity t) {
        Vec3d c = homeCenter();
        Vec3d focus = t != null ? t.getPos() : c;
        Vec3d hover = new Vec3d(c.x, c.y + 18, c.z);
        if (!isFlying()) takeOff();
        switch (air) {
            case ASCEND -> {
                faceTowards(focus, 5f);
                steer(hover, 0.10, 0.9);
                if (getPos().squaredDistanceTo(hover) < 16 || ++airTimer > 150) {
                    air = Air.BREATH;
                    airTimer = 0;
                    setBreathing(true);
                    sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 8f, 0.8f);
                }
            }
            case BREATH -> {
                steer(hover, 0.06, 0.35);
                airTimer++;
                airBreath(sw, focus);
                if (airTimer >= breathLength()) {
                    setBreathing(false);
                    air = Air.DESCEND;
                    airTimer = 0;
                }
            }
            case DESCEND -> {
                faceTowards(focus, 4f);
                double gy = groundY(sw, c.x, c.z, c.y);
                steer(new Vec3d(c.x, gy + 0.5, c.z), 0.10, 0.7);
                if (isOnGround() || getY() <= gy + 1.0 || ++airTimer > 220) land(sw);
            }
            default -> { }
        }
    }

    private int breathLength() {
        return getKind() == FIRE ? 130 : getKind() == WATER ? 150 : 180;
    }

    private void airBreath(ServerWorld sw, Vec3d focus) {
        int k = getKind();
        int t = airTimer;
        if (k == WATER) {
            // Torrente giratorio: un haz que barre toda la arena como un faro.
            double a = t * 0.07;
            float yaw = (float) (a * 57.29578) - 90f;
            setYaw(yaw); this.bodyYaw = yaw; this.headYaw = yaw;
            Vec3d dir = new Vec3d(Math.cos(a), -0.55, Math.sin(a)).normalize();
            if (t % 2 == 0) breatheDir(breathOrigin(), dir, 0.5f);
            if (t == 1 && !sw.isRaining()) sw.setWeather(0, 3000, true, false);
            return;
        }
        faceTowards(focus, 6f);
        Vec3d origin = breathOrigin();
        Vec3d aim = focus.add(0, 1, 0).subtract(origin).normalize();
        if (k == FIRE) {
            // Infierno: barrido ancho que va de lado a lado dejando fuego.
            double ang = Math.toRadians(-38 + 76 * (t / (double) breathLength()));
            Vec3d dir = aim.rotateY((float) ang);
            if (t % 2 == 0) breatheDir(origin, dir, 0.55f);
            if (t % 4 == 0) scorch(sw, origin, dir);
        } else {
            // Primordial: tres alientos seguidos (fuego, hielo, rayo).
            int sub = Math.min(2, t / 60);
            DragonType[] order = {DragonType.FIRE, DragonType.ICE, DragonType.LIGHTNING};
            if (getDragonType() != order[sub]) {
                setDragonType(order[sub]);
                triggerAnim("attack", "roar");
            }
            if (sub == 0) {
                if (t % 2 == 0) breatheDir(origin, aim.rotateY((float) Math.toRadians(Math.sin(t * 0.2) * 20)), 0.55f);
                if (t % 4 == 0) scorch(sw, origin, aim);
            } else if (sub == 1) {
                double pitch = Math.sin((t - 60) * 0.15) * 0.25;
                Vec3d dir = new Vec3d(aim.x, aim.y + pitch, aim.z).normalize().rotateY((float) Math.toRadians(Math.sin((t - 60) * 0.12) * 32));
                if (t % 2 == 0) breatheDir(origin, dir, 0.5f);
            } else {
                if (t % 2 == 0) breatheDir(origin, aim, 0.55f);
                if (t % 12 == 0) {
                    for (PlayerEntity p : playersNear(sw, 40)) {
                        double x = p.getX() + (random.nextDouble() - 0.5) * 6, z = p.getZ() + (random.nextDouble() - 0.5) * 6;
                        ev(EV_BOLT, x, groundY(sw, x, z, p.getY()), z, 18, 0, 0, 0);
                    }
                }
            }
        }
    }

    /** Prende el suelo donde cae el aliento. */
    private void scorch(ServerWorld sw, Vec3d origin, Vec3d dir) {
        boolean grief = sw.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_MOB_GRIEFING);
        for (int i = 2; i < 60; i++) {
            Vec3d p = origin.add(dir.multiply(i));
            BlockPos bp = BlockPos.ofFloored(p);
            if (!sw.getBlockState(bp).isAir()) {
                sw.spawnParticles(ParticleTypes.FLAME, p.x, p.y + 1, p.z, 10, 1.2, 0.2, 1.2, 0.03);
                BlockPos up = bp.up();
                if (grief && random.nextInt(3) == 0 && sw.getBlockState(up).isAir() && Blocks.FIRE.getDefaultState().canPlaceAt(sw, up)) {
                    sw.setBlockState(up, Blocks.FIRE.getDefaultState());
                }
                return;
            }
        }
    }

    /** Aterrizaje devastador. */
    private void land(ServerWorld sw) {
        setFlying(false);
        air = Air.NONE;
        airTimer = 0;
        setVelocity(0, 0, 0);
        triggerAnim("attack", "slam");
        sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 9f, 0.5f);
        sw.spawnParticles(ParticleTypes.POOF, getX(), getY() + 0.5, getZ(), 120, 6, 0.8, 6, 0.2);
        events.add(new double[]{EV_RING, getX(), getY(), getZ(), 1, 2, 22, 16});
        stunTicks = 20;
        globalCd = 60;
    }

    // =====================================================================
    //  Estilo de pelea: distancia preferida
    // =====================================================================
    /** {mínima, máxima} o null si pelea cuerpo a cuerpo. */
    @Nullable
    private double[] holdRange() {
        return switch (getKind()) {
            case WATER -> new double[]{14, 26};
            case ELEMENTAL -> switch (getDragonType()) {
                case ICE -> new double[]{12, 24};
                case LIGHTNING -> new double[]{7, 15};
                default -> null;
            };
            default -> null;
        };
    }

    private boolean locked() {
        return isDormant() || air != Air.NONE || awakenTicks > 0 || busy > 0 || stunTicks > 0 || chargeTicks > 0;
    }

    /** Bloquea la IA normal mientras el rey ejecuta una habilidad o está en el aire. */
    static class LockGoal extends Goal {
        private final KingDragonEntity k;
        LockGoal(KingDragonEntity k) {
            this.k = k;
            setControls(EnumSet.of(Control.MOVE, Control.JUMP, Control.LOOK));
        }
        @Override public boolean canStart() { return k.locked(); }
        @Override public boolean shouldContinue() { return k.locked(); }
        @Override public boolean canStop() { return true; }
    }

    /** Talassor y Arcanus (hielo/rayo) mantienen una distancia de combate y retroceden si se les acercan. */
    static class HoldDistanceGoal extends Goal {
        private final KingDragonEntity k;
        private int recalc;

        HoldDistanceGoal(KingDragonEntity k) {
            this.k = k;
            setControls(EnumSet.of(Control.MOVE));
        }

        @Override public boolean canStart() {
            LivingEntity t = k.getTarget();
            double[] r = k.holdRange();
            return r != null && t != null && t.isAlive() && !k.locked() && k.squaredDistanceTo(t) < (r[1] + 8) * (r[1] + 8);
        }
        @Override public boolean shouldContinue() { return canStart(); }
        @Override public void tick() {
            LivingEntity t = k.getTarget();
            double[] r = k.holdRange();
            if (t == null || r == null) return;
            double d = Math.sqrt(k.squaredDistanceTo(t));
            k.getLookControl().lookAt(t, 30f, 30f);
            if (--recalc > 0) return;
            recalc = 10;
            if (d < r[0]) {
                Vec3d away = k.getPos().subtract(t.getPos()).multiply(1, 0, 1);
                away = away.lengthSquared() < 1e-3 ? new Vec3d(1, 0, 0) : away.normalize();
                Vec3d goal = k.getPos().add(away.multiply(12));
                Vec3d c = k.homeCenter();
                if (goal.squaredDistanceTo(c.x, goal.y, c.z) > 26 * 26) goal = c;
                k.getNavigation().startMovingTo(goal.x, goal.y, goal.z, 1.25);
            } else if (d > r[1]) {
                k.getNavigation().startMovingTo(t, 1.05);
            } else {
                k.getNavigation().stop();
            }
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
