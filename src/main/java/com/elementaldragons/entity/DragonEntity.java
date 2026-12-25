package com.elementaldragons.entity;

import com.elementaldragons.ArmorSets;
import com.elementaldragons.DragonType;
import com.elementaldragons.ModItems;
import com.elementaldragons.network.CinematicPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityData;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.control.FlightMoveControl;
import net.minecraft.entity.ai.control.MoveControl;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.FlyGoal;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.ai.pathing.BirdNavigation;
import net.minecraft.entity.ai.pathing.EntityNavigation;
import net.minecraft.entity.ai.pathing.MobNavigation;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameRules;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Dragón elemental: crece por etapas, se doma, obedece órdenes, vuela con IA y se puede montar.
 */
public class DragonEntity extends PathAwareEntity implements GeoEntity {
    // ---- datos sincronizados ----
    private static final TrackedData<Integer> TYPE = DataTracker.registerData(DragonEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> BREATHING = DataTracker.registerData(DragonEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> FLYING = DataTracker.registerData(DragonEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Integer> GROWTH = DataTracker.registerData(DragonEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<String> OWNER = DataTracker.registerData(DragonEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Integer> ORDER = DataTracker.registerData(DragonEntity.class, TrackedDataHandlerRegistry.INTEGER);

    // ---- crecimiento (ticks): cría -> joven -> subadulto -> adulto ----
    public static final int[] GROWTH_POINTS = {0, 6000, 18000, 36000};
    private static final float[] RENDER_SCALE = {0.22f, 0.42f, 0.68f, 1.0f};
    private static final float[] HITBOX_SCALE = {0.25f, 0.45f, 0.72f, 1.0f};
    public static final int ADULT_TICKS = GROWTH_POINTS[3];

    // ---- órdenes ----
    public static final int ORDER_FOLLOW = 0;
    public static final int ORDER_WANDER = 1;
    public static final int ORDER_SIT = 2;

    private static final Set<Item> MEAT = Set.of(
            Items.BEEF, Items.COOKED_BEEF, Items.PORKCHOP, Items.COOKED_PORKCHOP, Items.MUTTON, Items.COOKED_MUTTON,
            Items.CHICKEN, Items.COOKED_CHICKEN, Items.RABBIT, Items.COOKED_RABBIT,
            Items.COD, Items.COOKED_COD, Items.SALMON, Items.COOKED_SALMON);

    // ---- animaciones ----
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.dragon.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.dragon.walk");
    private static final RawAnimation FLY = RawAnimation.begin().thenLoop("animation.dragon.fly");
    private static final RawAnimation GLIDE = RawAnimation.begin().thenLoop("animation.dragon.glide");
    private static final RawAnimation SIT = RawAnimation.begin().thenLoop("animation.dragon.sit");
    private static final RawAnimation BREATH = RawAnimation.begin().thenLoop("animation.dragon.breath");
    private static final RawAnimation BITE = RawAnimation.begin().thenPlay("animation.dragon.bite");
    private static final RawAnimation ROAR = RawAnimation.begin().thenPlay("animation.dragon.roar");
    private static final RawAnimation AWAKEN = RawAnimation.begin().thenPlay("animation.dragon.awaken");
    private static final RawAnimation SLAM = RawAnimation.begin().thenPlay("animation.dragon.slam");
    private static final RawAnimation TAILWHIP = RawAnimation.begin().thenPlay("animation.dragon.tailwhip");
    private static final RawAnimation CHARGE = RawAnimation.begin().thenPlay("animation.dragon.charge");
    private static final RawAnimation CAST = RawAnimation.begin().thenPlay("animation.dragon.cast");
    private static final RawAnimation FLY_BREATH = RawAnimation.begin().thenLoop("animation.dragon.fly_breath");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final Set<UUID> introduced = new HashSet<>();

    private final MoveControl groundMove;
    private final EntityNavigation groundNav;
    private final MoveControl flyMove;
    private final EntityNavigation flyNav;

    /** Entradas del jinete (cliente: teclas locales; servidor: paquete de red). */
    public boolean inUp, inDown, inBreath;

    private int flightTimer = 200;
    private boolean wantsLand;
    private int lastTakeoff;
    private int breathUsed, breathCooldown;
    private LivingEntity lastRider;

    public DragonEntity(EntityType<? extends DragonEntity> type, World world) {
        super(type, world);
        this.groundMove = this.moveControl;
        this.groundNav = this.navigation;
        this.flyMove = new FlightMoveControl(this, 20, true);
        BirdNavigation bird = new BirdNavigation(this, world);
        bird.setCanPathThroughDoors(false);
        bird.setCanSwim(true);
        this.flyNav = bird;
        this.experiencePoints = 500;
    }

    public static DefaultAttributeContainer.Builder createDragonAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 150.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
                .add(EntityAttributes.GENERIC_FLYING_SPEED, 0.7)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 12.0)
                .add(EntityAttributes.GENERIC_ARMOR, 10.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.8)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.6)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48.0);
    }

    public static boolean canSpawnHere(EntityType<DragonEntity> type, ServerWorldAccess world, SpawnReason reason, BlockPos pos, Random random) {
        return pos.getY() > 64 && random.nextInt(20) == 0 && MobEntity.canMobSpawn(type, world, reason, pos, random);
    }

    // =====================================================================
    //  Datos
    // =====================================================================
    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(TYPE, 0);
        builder.add(BREATHING, false);
        builder.add(FLYING, false);
        builder.add(GROWTH, ADULT_TICKS);
        builder.add(OWNER, "");
        builder.add(ORDER, ORDER_FOLLOW);
    }

    public DragonType getDragonType() { return DragonType.byIndex(dataTracker.get(TYPE)); }
    public void setDragonType(DragonType t) { dataTracker.set(TYPE, t.ordinal()); }
    public boolean isBreathing() { return dataTracker.get(BREATHING); }
    public void setBreathing(boolean b) { dataTracker.set(BREATHING, b); }
    public boolean isFlying() { return dataTracker.get(FLYING); }
    public int getGrowthTicks() { return dataTracker.get(GROWTH); }
    public int getOrder() { return dataTracker.get(ORDER); }
    public void setOrder(int o) { dataTracker.set(ORDER, o); }
    public boolean isTamed() { return !dataTracker.get(OWNER).isEmpty(); }
    public boolean isSitting() { return isTamed() && getOrder() == ORDER_SIT; }

    public int getStage() {
        int g = getGrowthTicks();
        if (g >= GROWTH_POINTS[3]) return 3;
        if (g >= GROWTH_POINTS[2]) return 2;
        if (g >= GROWTH_POINTS[1]) return 1;
        return 0;
    }

    /** Escala visual continua (sube poco a poco con el crecimiento). */
    public float getGrowthScale() {
        int g = getGrowthTicks();
        if (g >= GROWTH_POINTS[3]) return 1.0f;
        for (int i = 0; i < 3; i++) {
            if (g < GROWTH_POINTS[i + 1]) {
                float f = (g - GROWTH_POINTS[i]) / (float) (GROWTH_POINTS[i + 1] - GROWTH_POINTS[i]);
                return MathHelper.lerp(f, RENDER_SCALE[i], RENDER_SCALE[i + 1]);
            }
        }
        return 1.0f;
    }

    public boolean canFly() { return getStage() >= 1; }
    public boolean canBeRidden() { return getStage() >= 2; }

    public void setGrowthTicks(int g) {
        int before = getStage();
        dataTracker.set(GROWTH, Math.max(0, g));
        if (before != getStage() && !getWorld().isClient) updateStageAttributes(true);
    }

    protected void updateStageAttributes(boolean heal) {
        float f = (getStage() + 1) / 4.0f;
        float oldMax = getMaxHealth();
        set(EntityAttributes.GENERIC_MAX_HEALTH, 30 + 120 * f);
        set(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3 + 9 * f);
        set(EntityAttributes.GENERIC_ARMOR, 3 + 7 * f);
        set(EntityAttributes.GENERIC_SCALE, HITBOX_SCALE[getStage()]);
        if (heal) setHealth(Math.min(getMaxHealth(), getHealth() + Math.max(0, getMaxHealth() - oldMax)));
        else setHealth(Math.min(getHealth(), getMaxHealth()));
    }

    protected void set(net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> attr, double v) {
        EntityAttributeInstance inst = getAttributeInstance(attr);
        if (inst != null) inst.setBaseValue(v);
    }

    @Override
    public void tick() {
        super.tick();
        if (age % 10 == 0) calculateDimensions();
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (GROWTH.equals(data)) calculateDimensions();
    }

    /** Caja de visibilidad ampliada: la envergadura de las alas supera con mucho la hitbox. */
    public Box getVisibilityBoundingBox() {
        float s = getGrowthScale();
        return getBoundingBox().expand(7 * s, 3 * s, 7 * s);
    }

    // ---- dueño ----
    public boolean isOwner(Entity e) {
        return e instanceof PlayerEntity && isTamed() && e.getUuidAsString().equals(dataTracker.get(OWNER));
    }

    @Nullable
    public PlayerEntity getOwnerPlayer() {
        if (!isTamed()) return null;
        try {
            return getWorld().getPlayerByUuid(UUID.fromString(dataTracker.get(OWNER)));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void setOwner(PlayerEntity p) {
        dataTracker.set(OWNER, p.getUuidAsString());
        dataTracker.set(ORDER, ORDER_FOLLOW);
        setPersistent();
        setTarget(null);
    }

    // ---- guardado ----
    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("DragonType", dataTracker.get(TYPE));
        nbt.putInt("Growth", getGrowthTicks());
        nbt.putString("Owner", dataTracker.get(OWNER));
        nbt.putInt("Order", getOrder());
        nbt.putBoolean("Flying", isFlying());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        dataTracker.set(TYPE, nbt.getInt("DragonType"));
        dataTracker.set(GROWTH, nbt.contains("Growth") ? nbt.getInt("Growth") : ADULT_TICKS);
        dataTracker.set(OWNER, nbt.getString("Owner"));
        dataTracker.set(ORDER, nbt.getInt("Order"));
        boolean f = nbt.getBoolean("Flying");
        dataTracker.set(FLYING, f);
        applyFlightState(f);
        updateStageAttributes(false);
    }

    @Override
    public EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason reason, @Nullable EntityData data) {
        if (reason != SpawnReason.SPAWN_EGG) {
            setDragonType(DragonType.byIndex(random.nextInt(3)));
        }
        dataTracker.set(GROWTH, ADULT_TICKS);
        updateStageAttributes(true);
        flightTimer = 100 + random.nextInt(200);
        return super.initialize(world, difficulty, reason, data);
    }

    // =====================================================================
    //  Vuelo
    // =====================================================================
    @Override
    protected EntityNavigation createNavigation(World world) {
        MobNavigation nav = new MobNavigation(this, world);
        nav.setCanSwim(true);
        return nav;
    }

    private void applyFlightState(boolean f) {
        setNoGravity(f);
        this.moveControl = f ? flyMove : groundMove;
        this.navigation = f ? flyNav : groundNav;
    }

    public void setFlying(boolean f) {
        if (isFlying() == f) return;
        dataTracker.set(FLYING, f);
        applyFlightState(f);
        getNavigation().stop();
    }

    public void takeOff() {
        if (!canFly() || isFlying()) return;
        setFlying(true);
        lastTakeoff = age;
        wantsLand = false;
        setVelocity(getVelocity().add(0, 0.6, 0));
        velocityDirty = true;
    }

    protected void tickFlight(ServerWorld sw) {
        if (flightTimer > 0) flightTimer--;
        boolean wild = !isTamed();
        LivingEntity target = getTarget();

        if (isSitting()) {
            if (isFlying()) {
                setVelocity(getVelocity().add(0, -0.05, 0));
                if (isOnGround()) setFlying(false);
            }
            return;
        }

        if (isFlying()) {
            if (target == null && flightTimer <= 0 && (wild || getOrder() == ORDER_WANDER)) wantsLand = true;
            if (target != null) wantsLand = false;
            if (wantsLand) {
                setVelocity(getVelocity().add(0, -0.035, 0));
                if (isOnGround() && age - lastTakeoff > 20) {
                    setFlying(false);
                    wantsLand = false;
                    flightTimer = 400 + random.nextInt(600);
                }
            }
        } else if (canFly()) {
            boolean idleWander = flightTimer <= 0 && (wild || getOrder() == ORDER_WANDER) && target == null;
            boolean chase = target != null && (target.getY() - getY() > 4 || squaredDistanceTo(target) > 24 * 24);
            if (idleWander || chase) {
                takeOff();
                flightTimer = 600 + random.nextInt(900);
            }
        }
        if (isFlying() && age % 30 == 0) {
            playSound(SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1.5f * getGrowthScale(), 0.9f + getGrowthScale() * 0.2f);
        }
    }

    // =====================================================================
    //  Montura
    // =====================================================================
    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        Entity p = getFirstPassenger();
        if (p instanceof PlayerEntity player && isOwner(player)) return player;
        return null;
    }

    /** Coloca al jinete sobre la silla (centro del torso, algo adelantado). */
    public void updatePassengerPosition(Entity passenger, Entity.PositionUpdater updater) {
        if (!hasPassenger(passenger)) return;
        float s = getGrowthScale();
        Vec3d off = new Vec3d(0, 0, 0.7 * s).rotateY(-getYaw() * 0.017453292f);
        updater.accept(passenger, getX() + off.x, getY() + 3.06 * s, getZ() + off.z);
    }

    @Override
    public void travel(Vec3d input) {
        LivingEntity rider = getControllingPassenger();
        if (isAlive() && rider != null) {
            setYaw(rider.getYaw());
            this.prevYaw = getYaw();
            setPitch(rider.getPitch() * 0.5f);
            setRotation(getYaw(), getPitch());
            this.bodyYaw = getYaw();
            this.headYaw = this.bodyYaw;
            float side = rider.sidewaysSpeed * 0.5f;
            float fwd = rider.forwardSpeed;
            if (isFlying()) {
                flyRidden(rider, side, fwd);
            } else {
                setMovementSpeed((float) getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED));
                if (fwd < 0) fwd *= 0.25f;
                super.travel(new Vec3d(side, input.y, fwd));
            }
            return;
        }
        super.travel(input);
    }

    private void flyRidden(LivingEntity rider, float side, float fwd) {
        float maxSpeed = 1.15f * (0.55f + 0.45f * getGrowthScale());
        Vec3d look = rider.getRotationVector();
        double yawR = Math.toRadians(rider.getYaw());
        Vec3d left = new Vec3d(Math.cos(yawR), 0, Math.sin(yawR));
        double up = (inUp ? 1 : 0) - (inDown ? 1 : 0);
        Vec3d target;
        if (Math.abs(fwd) > 0.01f || Math.abs(side) > 0.01f) {
            target = look.multiply(fwd).add(left.multiply(side)).multiply(maxSpeed).add(0, up * 0.5, 0);
        } else {
            target = new Vec3d(0, up * 0.5, 0);
        }
        Vec3d v = getVelocity();
        v = v.add(target.subtract(v).multiply(0.12));
        setVelocity(v);
        move(MovementType.SELF, v);
        this.fallDistance = 0;
    }

    private void tickRider(ServerWorld sw, LivingEntity rider) {
        if (!isFlying() && inUp && canFly() && age - lastTakeoff > 10) takeOff();
        if (isFlying() && isOnGround() && !inUp && age - lastTakeoff > 15) setFlying(false);

        if (breathCooldown > 0) breathCooldown--;
        boolean fire = inBreath && breathCooldown <= 0 && getStage() >= 2;
        setBreathing(fire);
        if (fire) {
            breathUsed++;
            if (age % 2 == 0) breatheDir(breathOrigin(), rider.getRotationVector(), 1.0f);
            if (breathUsed > 100) { breathCooldown = 140; breathUsed = 0; }
        } else if (breathUsed > 0 && age % 4 == 0) {
            breathUsed--;
        }
    }

    // =====================================================================
    //  IA
    // =====================================================================
    @Override
    protected void initGoals() {
        goalSelector.add(0, new StayGoal(this));
        goalSelector.add(1, new BreathGoal(this));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.add(3, new FollowOwnerGoal(this));
        goalSelector.add(5, new GroundWander(this));
        goalSelector.add(5, new AirWander(this));
        goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 24f));
        goalSelector.add(7, new LookAroundGoal(this));
        targetSelector.add(1, new DefendOwnerGoal(this));
        targetSelector.add(2, new RevengeGoal(this));
        targetSelector.add(3, new ActiveTargetGoal<>(this, PlayerEntity.class, 10, true, false,
                e -> !isTamed() && getStage() >= 3 && (!respectsArmorSet() || ArmorSets.wornSet(e) != getDragonType())));
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null) {
            if (isOwner(target)) return;
            if (target instanceof DragonEntity other && other.isTamed() && isTamed()
                    && other.dataTracker.get(OWNER).equals(dataTracker.get(OWNER))) return;
        }
        super.setTarget(target);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld sw)) return;

        if (age % 20 == 0 && getGrowthTicks() < ADULT_TICKS) setGrowthTicks(getGrowthTicks() + 20);

        LivingEntity rider = getControllingPassenger();
        if (rider != null) {
            lastRider = rider;
            tickRider(sw, rider);
        } else {
            inUp = inDown = inBreath = false;
            if (lastRider != null) {
                if (isFlying() || !isOnGround()) {
                    lastRider.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 260, 0));
                }
                lastRider = null;
            }
            tickFlight(sw);
        }

        // Presentación (solo dragones salvajes adultos)
        if (introducesItself() && !isTamed() && getStage() >= 3 && age % 10 == 0) {
            for (ServerPlayerEntity p : sw.getPlayers(pl -> pl.squaredDistanceTo(this) < 48 * 48 && !pl.isSpectator() && canSee(pl))) {
                if (introduced.add(p.getUuid())) {
                    ServerPlayNetworking.send(p, new CinematicPayload(getId(), cinematicCode()));
                    triggerAnim("attack", "roar");
                    sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 4.0f, 0.9f);
                }
            }
        }
    }

    @Override
    public boolean tryAttack(Entity target) {
        boolean ok = super.tryAttack(target);
        if (ok && !getWorld().isClient) triggerAnim("attack", "bite");
        return ok;
    }

    @Override public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource source) { return false; }
    @Override public boolean canImmediatelyDespawn(double distance) { return false; }

    @Override
    public boolean isFireImmune() { return getDragonType() == DragonType.FIRE || super.isFireImmune(); }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return switch (getDragonType()) {
            case FIRE -> source.isIn(DamageTypeTags.IS_FIRE);
            case ICE -> source.isIn(DamageTypeTags.IS_FREEZING);
            case LIGHTNING -> source.isIn(DamageTypeTags.IS_LIGHTNING);
        } || super.isInvulnerableTo(source);
    }

    // =====================================================================
    //  Interacción: domar, alimentar, órdenes, montar
    // =====================================================================
    private ActionResult ok() {
        return getWorld().isClient ? ActionResult.SUCCESS : ActionResult.CONSUME;
    }

    private boolean isFavorite(ItemStack s) {
        Item i = s.getItem();
        return switch (getDragonType()) {
            case FIRE -> i == Items.PORKCHOP || i == Items.COOKED_PORKCHOP || i == Items.BEEF || i == Items.COOKED_BEEF;
            case ICE -> i == Items.COD || i == Items.COOKED_COD || i == Items.SALMON || i == Items.COOKED_SALMON;
            case LIGHTNING -> i == Items.CHICKEN || i == Items.COOKED_CHICKEN || i == Items.RABBIT || i == Items.COOKED_RABBIT;
        };
    }

    private void hearts(net.minecraft.particle.ParticleEffect effect) {
        if (getWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(effect, getX(), getY() + getHeight() * 0.8, getZ(), 8, getWidth() * 0.3, 0.4, getWidth() * 0.3, 0.02);
        }
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        boolean owner = isOwner(player);
        boolean server = !getWorld().isClient;

        // Elixir de crecimiento
        if (stack.isOf(ModItems.GROWTH_ELIXIR)) {
            if (!owner || getStage() >= 3) return ActionResult.PASS;
            if (server) {
                setGrowthTicks(GROWTH_POINTS[getStage() + 1]);
                if (!player.getAbilities().creativeMode) stack.decrement(1);
                hearts(ParticleTypes.HAPPY_VILLAGER);
                playSound(SoundEvents.ENTITY_GENERIC_EAT, 1f, 0.6f);
            }
            return ok();
        }

        // Bastón: ciclar orden
        if (stack.isOf(ModItems.DRAGON_STAFF)) {
            if (!owner) return ActionResult.PASS;
            if (server) cycleOrder(player);
            return ok();
        }

        // Reclamo: domar dragones salvajes
        if (stack.isOf(ModItems.DRAGON_LURE)) {
            if (isTamed()) return ActionResult.PASS;
            if (server) {
                if (getStage() < 3 || getHealth() <= getMaxHealth() * 0.3f) {
                    setOwner(player);
                    if (!player.getAbilities().creativeMode) stack.decrement(1);
                    hearts(ParticleTypes.HEART);
                    player.sendMessage(Text.translatable("message.elemental_dragons.tamed"), true);
                } else {
                    player.sendMessage(Text.translatable("message.elemental_dragons.too_strong"), true);
                    hearts(ParticleTypes.SMOKE);
                }
            }
            return ok();
        }

        // Carne: curar, acelerar crecimiento y domar crías salvajes
        if (MEAT.contains(stack.getItem())) {
            boolean needsHeal = getHealth() < getMaxHealth();
            boolean grows = getStage() < 3;
            if (!needsHeal && !grows && isTamed()) return ActionResult.PASS;
            if (server) {
                boolean fav = isFavorite(stack);
                heal(fav ? 20 : 8);
                if (grows) setGrowthTicks(getGrowthTicks() + (fav ? 1800 : 900));
                if (!player.getAbilities().creativeMode) stack.decrement(1);
                playSound(SoundEvents.ENTITY_GENERIC_EAT, 1f, 0.7f);
                if (!isTamed() && getStage() < 3) {
                    if (random.nextFloat() < (fav ? 0.30f : 0.12f)) {
                        setOwner(player);
                        hearts(ParticleTypes.HEART);
                        player.sendMessage(Text.translatable("message.elemental_dragons.tamed"), true);
                    } else {
                        hearts(ParticleTypes.SMOKE);
                    }
                } else {
                    hearts(ParticleTypes.HAPPY_VILLAGER);
                }
            }
            return ok();
        }

        // Mano vacía: montar / sentar
        if (stack.isEmpty() && owner) {
            if (player.isSneaking()) {
                if (server) {
                    setOrder(getOrder() == ORDER_SIT ? ORDER_FOLLOW : ORDER_SIT);
                    player.sendMessage(Text.translatable("message.elemental_dragons.order." + getOrder()), true);
                }
                return ok();
            }
            if (!canBeRidden()) {
                if (server) player.sendMessage(Text.translatable("message.elemental_dragons.too_young"), true);
                return ok();
            }
            if (server) {
                setOrder(ORDER_FOLLOW);
                player.startRiding(this);
            }
            return ok();
        }
        return super.interactMob(player, hand);
    }

    private void cycleOrder(PlayerEntity player) {
        int next = (getOrder() + 1) % 3;
        setOrder(next);
        getNavigation().stop();
        player.sendMessage(Text.translatable("message.elemental_dragons.order." + next), true);
    }

    /** Llamado por la flauta: acude al dueño. */
    public void callTo(PlayerEntity user) {
        if (hasPassengers()) return;
        setOrder(ORDER_FOLLOW);
        if (squaredDistanceTo(user) > 20 * 20) {
            Vec3d p = user.getPos().add(user.getRotationVector().multiply(-4, 0, -4));
            refreshPositionAndAngles(p.x, user.getY() + 1, p.z, getYaw(), 0);
            getNavigation().stop();
        } else if (canFly() && !isFlying()) {
            takeOff();
        }
    }

    // =====================================================================
    //  Botín y sonidos
    // =====================================================================
    @Override
    protected void dropLoot(DamageSource source, boolean causedByPlayer) {
        super.dropLoot(source, causedByPlayer);
        DragonType t = getDragonType();
        int stage = getStage();
        if (stage < 2) {
            dropStack(new ItemStack(ModItems.SCALES.get(t), 1 + random.nextInt(2 + stage * 2)));
            return;
        }
        float f = stage == 3 ? 1.0f : 0.6f;
        dropStack(new ItemStack(ModItems.SKINS.get(t), 1 + (int) ((3 + random.nextInt(5)) * f)));
        dropStack(new ItemStack(ModItems.SCALES.get(t), 2 + (int) ((6 + random.nextInt(9)) * f)));
        dropStack(new ItemStack(ModItems.DRAGON_BONE, 1 + (int) ((2 + random.nextInt(6)) * f)));
        dropStack(new ItemStack(ModItems.BLOODS.get(t), 1 + (int) ((1 + random.nextInt(3)) * f)));
        if (stage == 3 && random.nextInt(5) == 0) dropStack(new ItemStack(ModItems.EGGS.get(t)));
    }

    @Override protected SoundEvent getAmbientSound() {
        return getStage() < 2 ? SoundEvents.ENTITY_PARROT_IMITATE_ENDER_DRAGON : SoundEvents.ENTITY_ENDER_DRAGON_AMBIENT;
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {
        return getStage() < 2 ? SoundEvents.ENTITY_PARROT_HURT : SoundEvents.ENTITY_ENDER_DRAGON_HURT;
    }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ENTITY_ENDER_DRAGON_DEATH; }

    // ---- ganchos para los reyes dragón ----
    protected int cinematicCode() { return getDragonType().ordinal(); }
    protected boolean respectsArmorSet() { return true; }
    protected boolean introducesItself() { return true; }
    protected boolean allowsGroundBreath() { return true; }
    protected boolean wandersFreely() { return true; }
    protected net.minecraft.particle.ParticleEffect breathParticle(DragonType t) { return t.particle; }

    // =====================================================================
    //  Aliento
    // =====================================================================
    public Vec3d breathOrigin() {
        float s = getGrowthScale();
        Vec3d fwd = Vec3d.fromPolar(0, getYaw());
        return getPos().add(fwd.multiply(5.4 * s)).add(0, 3.9 * s, 0);
    }

    public void breatheDir(Vec3d from, Vec3d dir, float strength) {
        if (!(getWorld() instanceof ServerWorld sw)) return;
        DragonType t = getDragonType();
        float s = getGrowthScale();
        float mult = (0.3f + 0.7f * s) * strength;
        int reach = (int) (10 + 16 * s);
        for (int i = 1; i <= reach; i++) {
            Vec3d p = from.add(dir.multiply(i));
            double spread = (0.12 + i * 0.02) * (0.5 + s * 0.5);
            sw.spawnParticles(breathParticle(t), p.x, p.y, p.z, 2, spread, spread, spread, 0.01);
            if (i % 2 == 0) {
                Box box = new Box(p, p).expand(1.4 + 0.2 * s);
                for (LivingEntity e : sw.getEntitiesByClass(LivingEntity.class, box,
                        x -> x != this && !(x instanceof DragonEntity) && !hasPassenger(x) && !isOwner(x))) {
                    if (respectsArmorSet() && ArmorSets.wornSet(e) == t) continue;
                    applyBreath(sw, e, t, mult);
                }
            }
        }
    }

    public void breatheAt(LivingEntity target) {
        Vec3d from = breathOrigin();
        Vec3d dir = target.getEyePos().subtract(from).normalize();
        breatheDir(from, dir, 1.0f);
    }

    protected void applyBreath(ServerWorld sw, LivingEntity e, DragonType t, float mult) {
        boolean grief = sw.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING);
        switch (t) {
            case FIRE -> {
                e.setOnFireFor(5);
                e.damage(getDamageSources().mobAttack(this), 4f * mult);
                BlockPos bp = e.getBlockPos();
                if (grief && random.nextInt(6) == 0 && sw.getBlockState(bp).isAir()
                        && Blocks.FIRE.getDefaultState().canPlaceAt(sw, bp)) {
                    sw.setBlockState(bp, Blocks.FIRE.getDefaultState());
                }
            }
            case ICE -> {
                e.damage(getDamageSources().mobAttack(this), 3f * mult);
                e.setFrozenTicks(Math.min(e.getFrozenTicks() + 30, e.getMinFreezeDamageTicks() + 60));
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 2));
                BlockPos bp = e.getBlockPos();
                if (grief && random.nextInt(6) == 0 && sw.getBlockState(bp).isAir()
                        && Blocks.SNOW.getDefaultState().canPlaceAt(sw, bp)) {
                    sw.setBlockState(bp, Blocks.SNOW.getDefaultState());
                }
            }
            case LIGHTNING -> {
                e.damage(getDamageSources().mobAttack(this), 5f * mult);
                if (random.nextInt(25) == 0) {
                    LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(sw);
                    if (bolt != null) {
                        bolt.refreshPositionAfterTeleport(e.getPos());
                        sw.spawnEntity(bolt);
                    }
                }
            }
        }
    }

    // =====================================================================
    //  Objetivos
    // =====================================================================
    static class StayGoal extends Goal {
        private final DragonEntity d;
        StayGoal(DragonEntity d) {
            this.d = d;
            setControls(EnumSet.of(Control.MOVE, Control.JUMP));
        }
        @Override public boolean canStart() { return d.isSitting() && !d.hasPassengers(); }
        @Override public void start() { d.getNavigation().stop(); }
    }

    static class BreathGoal extends Goal {
        private final DragonEntity d;
        private int charge, nextAllowed;

        BreathGoal(DragonEntity d) {
            this.d = d;
            setControls(EnumSet.of(Control.MOVE, Control.LOOK));
        }

        @Override public boolean canStart() {
            LivingEntity t = d.getTarget();
            if (!d.allowsGroundBreath() || d.hasPassengers() || d.getStage() < 2 || t == null || !t.isAlive() || d.age < nextAllowed) return false;
            double dist = d.squaredDistanceTo(t);
            return dist > 25 && dist < 400 && d.canSee(t);
        }
        @Override public boolean shouldContinue() {
            LivingEntity t = d.getTarget();
            return t != null && t.isAlive() && charge < 75;
        }
        @Override public void start() {
            charge = 0;
            d.getNavigation().stop();
            d.setBreathing(true);
            d.getWorld().playSound(null, d.getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 3f, 1.2f);
        }
        @Override public void tick() {
            LivingEntity t = d.getTarget();
            if (t == null) return;
            d.getLookControl().lookAt(t, 30f, 30f);
            charge++;
            if (charge > 15 && charge % 2 == 0) d.breatheAt(t);
        }
        @Override public void stop() {
            d.setBreathing(false);
            nextAllowed = d.age + 100 + d.random.nextInt(100);
        }
    }

    static class FollowOwnerGoal extends Goal {
        private final DragonEntity d;
        private int recalc;

        FollowOwnerGoal(DragonEntity d) {
            this.d = d;
            setControls(EnumSet.of(Control.MOVE, Control.LOOK));
        }

        @Override public boolean canStart() {
            PlayerEntity o = d.getOwnerPlayer();
            return o != null && o.isAlive() && !o.isSpectator() && d.getOrder() == ORDER_FOLLOW && !d.hasPassengers()
                    && d.getTarget() == null && d.squaredDistanceTo(o) > (d.isFlying() ? 100 : 64);
        }
        @Override public boolean shouldContinue() {
            PlayerEntity o = d.getOwnerPlayer();
            return o != null && o.isAlive() && d.getOrder() == ORDER_FOLLOW && !d.hasPassengers()
                    && d.getTarget() == null && d.squaredDistanceTo(o) > 20;
        }
        @Override public void start() { recalc = 0; }
        @Override public void tick() {
            PlayerEntity o = d.getOwnerPlayer();
            if (o == null) return;
            double dist2 = d.squaredDistanceTo(o);
            if (dist2 > 3600) {
                d.refreshPositionAndAngles(o.getX() + 2, o.getY() + 1, o.getZ() + 2, d.getYaw(), 0);
                d.getNavigation().stop();
                return;
            }
            boolean ownerAir = o.getY() - d.getY() > 5 || dist2 > 900 || o.isFallFlying();
            if (!d.isFlying() && d.canFly() && ownerAir) d.takeOff();
            if (--recalc <= 0) {
                recalc = 10;
                d.getNavigation().startMovingTo(o, 1.25);
            }
            d.getLookControl().lookAt(o, 30f, 30f);
        }
        @Override public void stop() {
            d.getNavigation().stop();
            PlayerEntity o = d.getOwnerPlayer();
            if (d.isFlying() && o != null && o.isOnGround()) d.wantsLand = true;
        }
    }

    static class DefendOwnerGoal extends Goal {
        private final DragonEntity d;
        private LivingEntity victim;

        DefendOwnerGoal(DragonEntity d) {
            this.d = d;
            setControls(EnumSet.of(Control.TARGET));
        }

        @Override public boolean canStart() {
            if (!d.isTamed() || d.isSitting() || d.getStage() < 1 || d.hasPassengers()) return false;
            PlayerEntity o = d.getOwnerPlayer();
            if (o == null) return false;
            LivingEntity a = o.getAttacker();
            if (a == null || !a.isAlive() || a == d || d.isOwner(a)) a = o.getAttacking();
            if (a == null || !a.isAlive() || a == d || d.isOwner(a) || a instanceof DragonEntity) return false;
            victim = a;
            return true;
        }
        @Override public void start() { d.setTarget(victim); }
    }

    static class GroundWander extends WanderAroundFarGoal {
        private final DragonEntity d;
        GroundWander(DragonEntity d) { super(d, 1.0); this.d = d; }
        private boolean allowed() {
            return d.wandersFreely() && !d.isFlying() && !d.isSitting() && !d.hasPassengers() && (!d.isTamed() || d.getOrder() == ORDER_WANDER);
        }
        @Override public boolean canStart() { return allowed() && super.canStart(); }
        @Override public boolean shouldContinue() { return allowed() && super.shouldContinue(); }
    }

    static class AirWander extends FlyGoal {
        private final DragonEntity d;
        AirWander(DragonEntity d) { super(d, 1.0); this.d = d; }
        private boolean allowed() {
            return d.wandersFreely() && d.isFlying() && !d.wantsLand && !d.hasPassengers() && (!d.isTamed() || d.getOrder() == ORDER_WANDER);
        }
        @Override public boolean canStart() { return allowed() && super.canStart(); }
        @Override public boolean shouldContinue() { return allowed() && super.shouldContinue(); }
    }

    // =====================================================================
    //  Animaciones
    // =====================================================================
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 10, this::mainPredicate));
        controllers.add(new AnimationController<>(this, "attack", 0, state -> PlayState.STOP)
                .triggerableAnim("bite", BITE)
                .triggerableAnim("roar", ROAR)
                .triggerableAnim("awaken", AWAKEN)
                .triggerableAnim("slam", SLAM)
                .triggerableAnim("tailwhip", TAILWHIP)
                .triggerableAnim("charge", CHARGE)
                .triggerableAnim("cast", CAST));
    }

    private PlayState mainPredicate(AnimationState<DragonEntity> state) {
        if (isBreathing()) return state.setAndContinue(isFlying() ? FLY_BREATH : BREATH);
        if (isFlying()) {
            boolean cruising = getVelocity().horizontalLength() > 0.55 && getVelocity().y < 0.1;
            return state.setAndContinue(cruising ? GLIDE : FLY);
        }
        if (isSitting()) return state.setAndContinue(SIT);
        if (state.isMoving()) return state.setAndContinue(WALK);
        return state.setAndContinue(IDLE);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
