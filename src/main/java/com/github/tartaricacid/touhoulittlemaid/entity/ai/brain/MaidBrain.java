package com.github.tartaricacid.touhoulittlemaid.entity.ai.brain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidBrainSetupEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHealSelf;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidPanic;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidWorkMeal;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.VehicleManager;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.sensor.MaidPickupEntitiesSensor;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockAction;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;

/**
 * PORT: upstream entity/ai/brain/MaidBrain. Schedule and shared targets live
 * here while 1.7.10 EntityAITasks arbitrates movement and look behaviours.
 */
public final class MaidBrain {

    public static final MemoryKey<List<EntityLivingBase>> NEARBY_LIVING = new MemoryKey<>();
    public static final MemoryKey<EntityCreeper> NEAREST_HOSTILE = new MemoryKey<>();
    public static final MemoryKey<Boolean> GOING_TO_BREATH = new MemoryKey<>();
    public static final MemoryKey<MaidActivity> HOME_SCHEDULE_WALK = new MemoryKey<>();
    public static final MemoryKey<MaidEdibleBlockAction> EDIBLE_BLOCK_ACTION = new MemoryKey<>();

    /** Matches upstream {@code MaidRunAwayTask} panic window. */
    private static final int PANIC_TICKS = 100;
    private static final int SENSOR_INTERVAL = 20;
    private static final int PICKUP_SENSOR_INTERVAL = 30;
    private static final double CREEPER_RANGE = 8.0D;

    private final EntityMaid maid;
    private final EntityAIMaidHealSelf healMeal;
    private final EntityAIMaidWorkMeal workMeal;
    private final EntityAIMaidWorkMeal rideWorkMeal;
    private final Map<MemoryKey<?>, Object> memories = new HashMap<>();
    private MaidActivity activity;
    private MaidActivity scheduledPhase;
    private EnumMap<MaidActivity, List<ExtraBehavior>> extraBehaviors;
    private List<ExtraSensor> extraSensors;
    private int aiTimeTick = Integer.MIN_VALUE;
    private long aiTimeNanos;
    private boolean aiTimeLogged;

    public MaidBrain(EntityMaid maid) {
        this.maid = maid;
        this.healMeal = new EntityAIMaidHealSelf(maid);
        this.workMeal = new EntityAIMaidWorkMeal(maid, MaidActivity.WORK);
        this.rideWorkMeal = new EntityAIMaidWorkMeal(maid, MaidActivity.RIDE_WORK);
    }

    public MaidActivity getActivity() {
        return this.activity;
    }

    public EntityCreeper getNearestHostile() {
        return getMemory(NEAREST_HOSTILE).orElse(null);
    }

    /** In-memory state belongs to this maid and is rebuilt after loading a save. */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> getMemory(MemoryKey<T> key) {
        return Optional.ofNullable((T) this.memories.get(Objects.requireNonNull(key, "key")));
    }

    public <T> void setMemory(MemoryKey<T> key, T value) {
        this.memories.put(Objects.requireNonNull(key, "key"), Objects.requireNonNull(value, "value"));
    }

    public void eraseMemory(MemoryKey<?> key) {
        this.memories.remove(Objects.requireNonNull(key, "key"));
    }

    /** Register a sensor on the server. It first runs on the next Brain tick. */
    public void addSensor(int interval, Consumer<EntityMaid> sensor) {
        Objects.requireNonNull(sensor, "sensor");
        if (interval < 1) {
            throw new IllegalArgumentException("Sensor interval must be positive");
        }
        if (this.maid.worldObj.isRemote) {
            return;
        }
        if (this.extraSensors == null) {
            this.extraSensors = new ArrayList<>();
        }
        this.extraSensors.add(new ExtraSensor(interval, sensor, this.maid.ticksExisted));
    }

    private void addBehavior(MaidActivity activity, int priority, EntityAIBase behavior) {
        Objects.requireNonNull(activity, "activity");
        Objects.requireNonNull(behavior, "behavior");
        if (this.maid.worldObj.isRemote) {
            return;
        }
        if (this.extraBehaviors == null) {
            this.extraBehaviors = new EnumMap<>(MaidActivity.class);
        }
        for (List<ExtraBehavior> goals : this.extraBehaviors.values()) {
            for (ExtraBehavior goal : goals) {
                if (goal.behavior == behavior) {
                    throw new IllegalArgumentException("A maid behavior instance can only be registered once");
                }
            }
        }
        this.extraBehaviors.computeIfAbsent(activity, ignored -> new ArrayList<>())
            .add(new ExtraBehavior(priority, behavior));
        if (activity == MaidActivity.CORE || activity == this.activity) {
            this.maid.tasks.addTask(priority, behavior);
        }
    }

    /** Base day phase used by seat lifecycles, with panic preserved. */
    public MaidActivity getBaseActivity() {
        return this.activity == null ? scheduledActivity() : this.activity.unmountedVariant();
    }

    /** Server-side only; called once per living tick. */
    public void tick() {
        if (this.maid.worldObj.isRemote || this.maid.isNoAi() || this.maid.isMaidGuiOpen()) {
            return;
        }
        if (!GeneralConfig.maidAiTimeDebug) {
            tickBrain();
            return;
        }
        // PORT: upstream Brain runs sensors and behaviors together; native goals run later on 1.7.10.
        long started = System.nanoTime();
        try {
            tickBrain();
        } finally {
            recordAiTime(System.nanoTime() - started);
        }
    }

    /** Accumulate one server AI phase; the living update reports the completed tick. */
    public void recordAiTime(long elapsedNanos) {
        if (!GeneralConfig.maidAiTimeDebug || this.maid.worldObj.isRemote || this.maid.isNoAi()) {
            return;
        }
        if (this.aiTimeTick != this.maid.ticksExisted) {
            this.aiTimeTick = this.maid.ticksExisted;
            this.aiTimeNanos = 0L;
            this.aiTimeLogged = false;
        }
        this.aiTimeNanos += elapsedNanos;
    }

    /** Report both Brain and native goals together, including ticks that skip the native AI phase. */
    public void finishAiTime() {
        if (!GeneralConfig.maidAiTimeDebug || this.maid.worldObj.isRemote || this.maid.isNoAi()) {
            return;
        }
        if (this.aiTimeTick == this.maid.ticksExisted && !this.aiTimeLogged && this.aiTimeNanos > 50_000_000L) {
            this.aiTimeLogged = true;
            int range = this.maid.isHomeMode() && this.maid.hasHome() ? Math.round(this.maid.func_110174_bM())
                : GeneralConfig.maidNonHomeRange;
            TouhouLittleMaid.LOGGER.error(
                "Maid's AI taking too long! Time: {} ms, Pos: ({},{},{}), Task ID: {}, Search Range: {}",
                this.aiTimeNanos / 1_000_000.0D,
                MathHelper.floor_double(this.maid.posX),
                MathHelper.floor_double(this.maid.posY),
                MathHelper.floor_double(this.maid.posZ),
                this.maid.getTask()
                    .getId(),
                range);
        }
    }

    private void tickBrain() {
        tickPanic();
        boolean panicEnabled = this.maid.getTask()
            .enablePanic(this.maid);
        if (this.activity == null || sensorTick(SENSOR_INTERVAL)) {
            senseLiving();
        }
        if (this.activity == null || sensorTick(PICKUP_SENSOR_INTERVAL)) {
            MaidPickupEntitiesSensor.update(this.maid);
        }
        senseHostile(panicEnabled);
        MaidActivity scheduled = scheduledActivity();
        updateHomeScheduleWalk(scheduled);
        MaidActivity next = computeActivity(panicEnabled, scheduled);
        if (next == MaidActivity.PANIC && EntityAIMaidPanic.hasFleeTarget(this.maid)) {
            leaveMountOrSitForDanger();
        }
        if (next != this.activity) {
            MaidActivity previous = this.activity;
            if (next == MaidActivity.PANIC || next != next.unmountedVariant()) {
                this.maid.getNavigator()
                    .clearPathEntity();
            }
            this.activity = next;
            this.maid.onActivityChanged(next);
            switchExtraBehaviors(previous, next);
            if (previous == null) {
                MaidBrainSetupEvent setup = new MaidBrainSetupEvent(this.maid, this::addBehavior);
                ExtraMaidBrainManager.setup(setup);
                MinecraftForge.EVENT_BUS.post(setup);
            }
        }
        if (this.extraSensors != null) {
            int count = this.extraSensors.size();
            for (int i = 0; i < count; i++) {
                this.extraSensors.get(i)
                    .tick(this.maid);
            }
        }
        tickPeriodicMeals();
    }

    // PORT: upstream Brain ticks all sensors before startEachNonRunningBehavior.
    private void tickPeriodicMeals() {
        // CORE healing remains active while sitting, riding, resting or panicking; WORK tasks only
        // advance their own rate counter in their registered activity. NoAI/GUI/server gates are in tick().
        if (this.maid.isEntityAlive()) {
            this.healMeal.tickOnce();
            this.workMeal.tickOnce();
            this.rideWorkMeal.tickOnce();
        }
    }

    private void leaveMountOrSitForDanger() {
        if (!shouldLeaveMountForDanger()) {
            return;
        }
        this.maid.setSitting(false);
        if (this.maid.ridingEntity != null) {
            this.maid.mountEntity(null);
        }
    }

    private boolean shouldLeaveMountForDanger() {
        Entity vehicle = this.maid.ridingEntity;
        if (vehicle == null) {
            return true;
        }
        if (vehicle instanceof EntityBroomSeat seat) {
            EntityBroom broom = seat.getBroom();
            return broom == null || !(broom.riddenByEntity instanceof EntityPlayer);
        }
        if (VehicleManager.INSTANCE.hasPlayerPassenger(vehicle)) {
            return false;
        }
        return !(vehicle.riddenByEntity instanceof EntityPlayer);
    }

    private void switchExtraBehaviors(MaidActivity previous, MaidActivity next) {
        if (this.extraBehaviors == null) {
            return;
        }
        for (ExtraBehavior goal : this.extraBehaviors.getOrDefault(previous, List.of())) {
            this.maid.tasks.removeTask(goal.behavior);
        }
        for (ExtraBehavior goal : this.extraBehaviors.getOrDefault(next, List.of())) {
            this.maid.tasks.addTask(goal.priority, goal.behavior);
        }
    }

    private void tickPanic() {
        if (!this.maid.isPanicActive()) {
            return;
        }
        this.maid.setPanicTicks(this.maid.getPanicTicks() - 1);
    }

    // PORT: upstream MaidUpdateActivityFromSchedule queues a walk to the new restriction center.
    private void updateHomeScheduleWalk(MaidActivity scheduled) {
        if (!this.maid.isHomeMode() || !this.maid.hasHome()) {
            eraseMemory(HOME_SCHEDULE_WALK);
        } else if (this.scheduledPhase != null && this.scheduledPhase != scheduled) {
            setMemory(HOME_SCHEDULE_WALK, scheduled);
        }
        this.scheduledPhase = scheduled;
    }

    private MaidActivity computeActivity(boolean panicEnabled, MaidActivity scheduled) {
        if (panicEnabled && (this.maid.isPanicActive() || getNearestHostile() != null)) {
            return MaidActivity.PANIC;
        }
        // PORT: entity/ai/brain/task/MaidUpdateActivityFromSchedule. Work-point
        // seats are released outside work; beds and other activity seats own their lifecycle.
        if (scheduled != MaidActivity.WORK && this.maid.ridingEntity != null
            && !(this.maid.ridingEntity instanceof EntitySit)
            && this.maid.getTask()
                .workPointTask(this.maid)) {
            this.maid.mountEntity(null);
        }
        return this.maid.isSitting() || this.maid.ridingEntity != null ? scheduled.rideVariant() : scheduled;
    }

    // PORT: upstream MaidNearestLivingEntitySensor. Keep visibility checks lazy through EntitySenses.
    private void senseLiving() {
        IMaidTask searchTask = scheduledActivity() == MaidActivity.WORK ? this.maid.getTask()
            : MaidTaskManager.getIdleTask();
        List<EntityLivingBase> nearby = this.maid.worldObj
            .getEntitiesWithinAABB(EntityLivingBase.class, searchTask.searchDimension(this.maid));
        nearby.removeIf(entity -> entity == this.maid || !entity.isEntityAlive());
        nearby.sort(Comparator.comparingDouble(this.maid::getDistanceSqToEntity));
        setMemory(NEARBY_LIVING, List.copyOf(nearby));
    }

    // PORT: upstream entity/ai/brain/sensor/MaidHostilesSensor.
    private void senseHostile(boolean panicEnabled) {
        if (!panicEnabled) {
            eraseMemory(NEAREST_HOSTILE);
            return;
        }
        EntityCreeper previous = getNearestHostile();
        if (previous != null && (!previous.isEntityAlive() || previous.worldObj != this.maid.worldObj
            || this.maid.getDistanceSqToEntity(previous) >= CREEPER_RANGE * CREEPER_RANGE)) {
            eraseMemory(NEAREST_HOSTILE);
        }
        if (this.activity != null && !sensorTick(SENSOR_INTERVAL)) {
            return;
        }
        for (EntityLivingBase entity : getMemory(NEARBY_LIVING).orElse(List.of())) {
            if (this.maid.getDistanceSqToEntity(entity) >= CREEPER_RANGE * CREEPER_RANGE) {
                break;
            }
            // The upstream sensor is keyed by EntityType.CREEPER, excluding distinct modded types.
            if (entity.getClass() == EntityCreeper.class && this.maid.canEntityBeSeen(entity)) {
                setMemory(NEAREST_HOSTILE, (EntityCreeper) entity);
                return;
            }
        }
        eraseMemory(NEAREST_HOSTILE);
    }

    private boolean sensorTick(int interval) {
        return Math.floorMod(this.maid.ticksExisted + this.maid.getEntityId(), interval) == 0;
    }

    private MaidActivity scheduledActivity() {
        return this.maid.getSchedule()
            .getActivityAt(this.maid.worldObj.getWorldTime());
    }

    /** Used by {@code attackEntityFrom} to start the panic window. */
    public void startPanic() {
        this.maid.setPanicTicks(PANIC_TICKS);
    }

    private record ExtraBehavior(int priority, EntityAIBase behavior) {}

    private static final class ExtraSensor {

        private final int interval;
        private final Consumer<EntityMaid> sensor;
        private int nextTick;

        private ExtraSensor(int interval, Consumer<EntityMaid> sensor, int nextTick) {
            this.interval = interval;
            this.sensor = sensor;
            this.nextTick = nextTick;
        }

        private void tick(EntityMaid maid) {
            if (maid.ticksExisted - this.nextTick >= 0) {
                this.nextTick = maid.ticksExisted + this.interval;
                this.sensor.accept(maid);
            }
        }
    }

    /** Create one key per memory type and share it between the sensor and its consumers. */
    public static final class MemoryKey<T> {
    }
}
