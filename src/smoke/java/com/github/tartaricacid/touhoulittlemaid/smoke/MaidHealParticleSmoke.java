package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntitySpellParticleFX;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.client.RenderMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBreath;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Actual integrated-server starts, native mobSpell capture and a bounded server-only stall. */
@Mod(
    modid = "maid_heal_particle_smoke",
    name = "Maid heal particle client smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
@SideOnly(Side.CLIENT)
public final class MaidHealParticleSmoke {

    private static final long EARLIEST_MILLIS = 1_400;
    private static final long DEADLINE_MILLIS = 2_200;
    private static final long STALL_WATCHDOG_MILLIS = 3_500;
    private static final String SCREENSHOT = "01-native-heal-particles.png";
    private static final ItemFood BREATH_FOOD = new ItemFood(6, 0.6F, false)
        .setPotionEffect(Potion.waterBreathing.id, 60, 0, 1.0F);
    private static final ItemFood HEAL_FOOD = new ItemFood(6, 0.6F, false);
    private static final Scenario[] SCENARIOS = Scenario.values();

    private final List<String> evidence = new ArrayList<>();
    private final String runCase = System.getProperty("tlm.heal.particle.case", "fixed");
    private final String runSource = System.getProperty("tlm.heal.particle.source", "breath");
    private final boolean healMealSource = "heal-meal".equals(runSource);
    private volatile int requestedSpawn;
    private volatile int requestedStart = -1;
    private volatile int spawnedCase = -1;
    private volatile int startedCase = -1;
    private volatile int entityId = -1;
    private volatile long serverTicks;
    private volatile Throwable serverFailure;
    private volatile Pause activePause;
    private volatile boolean done;
    private EntityMaid serverMaid;
    private EntityPlayerMP owner;
    private int ticks;
    private int scenarioIndex;
    private int phase;
    private int renderedFrames;
    private int observedEntityId = -1;
    private long phaseStartedNanos = System.nanoTime();
    private boolean suppressed;
    private boolean screenshotSaved;
    private EffectRenderer originalRenderer;
    private RecordingRenderer recorder;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        GameRegistry.registerItem(BREATH_FOOD, "heal_particle_breath_food");
        if (healMealSource) {
            GameRegistry.registerItem(HEAL_FOOD, "heal_particle_ordinary_food");
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        require("breath".equals(runSource) || healMealSource, "known particle source");
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private ItemFood food() {
        return healMealSource ? HEAL_FOOD : BREATH_FOOD;
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        ++serverTicks;
        try {
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null) return;
            WorldServer world = server.worldServerForDimension(0);
            if (world == null || world.playerEntities.isEmpty()) return;
            if (owner == null) {
                owner = (EntityPlayerMP) world.playerEntities.get(0);
                prepareWorld(world);
            }
            if (spawnedCase < requestedSpawn) spawn(world, requestedSpawn);
            if (requestedStart == spawnedCase && startedCase < requestedStart) {
                runPausedScenario(world, requestedStart);
            }
        } catch (Throwable failure) {
            serverFailure = failure;
            releaseServer();
        }
    }

    private void prepareWorld(WorldServer world) {
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000);
        world.getWorldInfo()
            .setRaining(false);
        for (int x = -1; x <= 1; ++x) {
            for (int z = -1; z <= 1; ++z) world.theChunkProviderServer.loadChunk(x, z);
        }
        for (int x = -4; x <= 4; ++x) {
            for (int z = -1; z <= 8; ++z) world.setBlock(x, 79, z, Blocks.stone);
        }
        owner.setPositionAndUpdate(0.5D, 80.0D, 0.5D);
    }

    private void spawn(WorldServer world, int index) {
        if (serverMaid != null) serverMaid.setDead();
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(0.5D, 80.0D, 4.5D);
        maid.setMaidOwner(owner);
        maid.setHomeMode(true);
        maid.setSitting(true);
        maid.setPickupEnabled(false);
        maid.setCustomNameTag("Heal particles: " + SCENARIOS[index].name());
        removeGoals(maid.tasks);
        removeGoals(maid.targetTasks);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(food()));
        maid.setHealth(SCENARIOS[index] == Scenario.FULL_HEALTH ? maid.getMaxHealth() : 10.0F);
        require(world.spawnEntityInWorld(maid), "spawn actual server maid");
        serverMaid = maid;
        entityId = maid.getEntityId();
        spawnedCase = index;
    }

    private static void removeGoals(EntityAITasks goals) {
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<>(goals.taskEntries)) {
            goals.removeTask(entry.action);
        }
    }

    private void runPausedScenario(WorldServer world, int index) throws InterruptedException {
        require(
            world.getEntityTracker()
                .getTrackingPlayers(serverMaid)
                .contains(owner),
            "real client owner is already a native entity tracker watcher");
        Pause pause = new Pause(index, serverTicks, serverMaid.ticksExisted);
        activePause = pause;
        try {
            startAndInterrupt(world, pause, 1);
            if (SCENARIOS[index] == Scenario.SAME_TICK) startAndInterrupt(world, pause, 2);
            pause.stalled = true;
            startedCase = index;
            // This blocks only the integrated server. Local Netty, client ticks and rendering continue.
            // The second event deliberately uses a different wall-clock instant in the same server tick.
            if (SCENARIOS[index] == Scenario.SEPARATED && !pause.release.await(250, TimeUnit.MILLISECONDS)) {
                startAndInterrupt(world, pause, 2);
            }
            long remaining = STALL_WATCHDOG_MILLIS - millis(System.nanoTime() - pause.startedNanos);
            require(
                remaining > 0 && pause.release.await(remaining, TimeUnit.MILLISECONDS),
                "bounded server stall watchdog: client must finish the wall-clock assertion");
        } finally {
            pause.endEntityTick = serverMaid.ticksExisted;
            pause.finished = true;
            pause.release.countDown();
        }
    }

    private void startAndInterrupt(WorldServer world, Pause pause, int ordinal) {
        if (healMealSource) {
            startHealMealAndInterrupt(pause, ordinal);
            return;
        }
        int x = (int) Math.floor(serverMaid.posX);
        int y = (int) Math.floor(serverMaid.posY + serverMaid.getEyeHeight());
        int z = (int) Math.floor(serverMaid.posZ);
        require(world.isAirBlock(x, y, z), "dry stage before submerged breath goal");
        EntityAIMaidBreath goal = new EntityAIMaidBreath(serverMaid);
        world.setBlock(x, y, z, Blocks.water, 0, 2);
        try {
            serverMaid.setAir(80);
            require(goal.shouldExecute(), "native low-air breath goal selects nutrition food");
            pause.lastStartNanos = System.nanoTime();
            goal.startExecuting();
            require(serverMaid.isUsingItem(), "actual breath goal enters production item start");
            float expected = SCENARIOS[pause.index] == Scenario.FULL_HEALTH ? serverMaid.getMaxHealth()
                : 10.0F + 2.64F * ordinal;
            require(
                Math.abs(serverMaid.getHealth() - expected) < 0.001F,
                "immediate server nutrition health=" + expected);
            require(!serverMaid.isPotionActive(Potion.waterBreathing.id), "effect is not applied before consumption");
        } finally {
            goal.resetTask();
            world.setBlockToAir(x, y, z);
        }
        require(!serverMaid.isUsingItem(), "native goal reset interrupts consumption");
        ItemStack remaining = serverMaid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        require(remaining != null && remaining.stackSize == 1 && remaining.getItem() == BREATH_FOOD, "food unconsumed");
        pause.starts = ordinal;
    }

    private void startHealMealAndInterrupt(Pause pause, int ordinal) {
        try {
            pause.lastStartNanos = System.nanoTime();
            // Use the public meal-selection entry, including bauble callbacks and the default rule.
            // A direct start also covers FULL_HEALTH, which the automatic heal goal will not select.
            serverMaid.startMeal(MaidInventory.MAIN_HAND, MaidMealType.HEAL_MEAL);
            require(serverMaid.isUsingItem(), "real HEAL_MEAL entry starts ordinary food use");
            float expected = SCENARIOS[pause.index] == Scenario.FULL_HEALTH ? serverMaid.getMaxHealth()
                : 10.0F + 2.64F * ordinal;
            require(
                Math.abs(serverMaid.getHealth() - expected) < 0.001F,
                "immediate default meal nutrition health=" + expected);
        } finally {
            serverMaid.stopUsingItem();
        }
        require(!serverMaid.isUsingItem(), "ordinary meal consumption interrupted");
        ItemStack remaining = serverMaid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        require(
            remaining != null && remaining.stackSize == 1 && remaining.getItem() == HEAL_FOOD,
            "ordinary food unconsumed");
        pause.starts = ordinal;
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            mc.gameSettings.particleSetting = 0;
            mc.gameSettings.thirdPersonView = 0;
            mc.gameSettings.gammaSetting = 1.0F;
            if (ticks == 40) {
                mc.launchIntegratedServer(
                    "MaidHealParticles-" + System.currentTimeMillis(),
                    "Maid heal particle native client regression",
                    new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
                phaseStartedNanos = System.nanoTime();
            }
            if (serverFailure != null) throw new AssertionError("integrated server fixture", serverFailure);
            require(ticks < 6000, "global client tick timeout");
            require(millis(System.nanoTime() - phaseStartedNanos) < 90_000, "phase timeout " + phase);
            if (mc.theWorld == null || mc.thePlayer == null || spawnedCase != scenarioIndex) return;
            mc.displayGuiScreen(null);
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.prevRotationYaw = 0;
            mc.thePlayer.rotationPitch = 10;
            mc.thePlayer.prevRotationPitch = 10;
            if (phase == 0) {
                if (!(mc.theWorld.getEntityByID(entityId) instanceof EntityMaid maid) || renderedFrames < 3) return;
                require(maid.isEntityAlive(), "synced live entity before starting");
                require(food().getMaxItemUseDuration(new ItemStack(food())) == 32, "native food is 32 ticks");
                installRecorder(mc);
                recorder.begin(maid);
                requestedStart = scenarioIndex;
                next(1);
            } else if (phase == 1) {
                Pause pause = activePause;
                if (pause == null || pause.index != scenarioIndex || startedCase != scenarioIndex) return;
                require(pause.stalled && !pause.finished, "server actually entered bounded stall");
                next(2);
            } else if (phase == 2) {
                checkWhileServerStalled(mc, activePause);
            } else if (phase == 3 && activePause.finished) {
                require(
                    activePause.endEntityTick == activePause.startEntityTick,
                    "no entity ticks passed during stall");
                if (++scenarioIndex == SCENARIOS.length) {
                    finish(mc, null);
                } else {
                    suppressed = false;
                    renderedFrames = 0;
                    requestedSpawn = scenarioIndex;
                    next(0);
                }
            }
        } catch (Throwable failure) {
            finish(mc, failure);
        }
    }

    private void installRecorder(Minecraft mc) {
        if (recorder != null) return;
        originalRenderer = mc.effectRenderer;
        recorder = new RecordingRenderer(mc.theWorld, mc.getTextureManager());
        mc.effectRenderer = recorder;
    }

    private void checkWhileServerStalled(Minecraft mc, Pause pause) {
        long now = System.nanoTime();
        long elapsed = millis(now - pause.startedNanos);
        require(!pause.finished && serverTicks == pause.startServerTick, "server stays paused while client renders");
        require(
            recorder.wrongThread == null,
            "particles are created on the client main thread: " + recorder.wrongThread);
        Scenario scenario = SCENARIOS[scenarioIndex];
        if (!suppressed && elapsed >= 600 && (scenario == Scenario.DEAD || scenario == Scenario.REMOVED)) {
            EntityMaid maid = recorder.target;
            if (scenario == Scenario.DEAD) {
                maid.setHealth(0.0F);
                require(!maid.isEntityAlive(), "client entity died before delayed particle callback");
            } else {
                require(mc.theWorld.removeEntityFromWorld(entityId) == maid, "remove actual client entity");
                require(mc.theWorld.getEntityByID(entityId) == null, "entity ID is absent from current client world");
            }
            suppressed = true;
        }
        if (suppressed && scenario == Scenario.DEAD) {
            // Keep the dying native entity registered so this case exercises the alive check,
            // independently of the following missing-entity case and vanilla's 20-tick removal.
            recorder.target.deathTime = 0;
            require(mc.theWorld.getEntityByID(entityId) == recorder.target, "dying entity remains in client world");
            require(!recorder.target.isEntityAlive(), "dying entity stays non-alive until callback");
        }
        List<Sample> samples = recorder.snapshot();
        if (!samples.isEmpty()) {
            require(
                millis(samples.get(0).nanos - pause.startedNanos) >= EARLIEST_MILLIS,
                "no early red mobSpell particles");
        }
        if (millis(now - pause.lastStartNanos) < DEADLINE_MILLIS || pause.starts < scenario.starts) return;
        int minimum = scenario.starts * 7;
        int maximum = scenario.starts * 9;
        boolean suppressedScenario = scenario == Scenario.DEAD || scenario == Scenario.REMOVED;
        int expectedMin = suppressedScenario ? 0 : minimum;
        int expectedMax = suppressedScenario ? 0 : maximum;
        String observation = "scenario=" + scenario
            + " particles="
            + samples.size()
            + " starts="
            + pause.starts
            + " elapsedMs="
            + elapsed
            + " serverTickDelta="
            + (serverTicks - pause.startServerTick)
            + " entityTickAtStart="
            + pause.startEntityTick
            + " samples="
            + sampleTimes(samples, pause.startedNanos)
            + " interrupted=true foodRemaining=1";
        record(observation);
        require(
            samples.size() >= expectedMin && samples.size() <= expectedMax,
            "native wall-clock particle deadline: expected " + expectedMin + ".." + expectedMax + "; " + observation);
        if (!samples.isEmpty()) {
            require(
                millis(samples.get(samples.size() - 1).nanos - pause.lastStartNanos) <= DEADLINE_MILLIS,
                "last burst arrived by its wall-clock deadline");
        }
        if (scenario == Scenario.SEPARATED) checkIndependentGroups(samples, pause);
        if (scenario == Scenario.STALL)
            require(screenshotSaved, "native screenshot captured while red particles were present");
        pause.release.countDown();
        next(3);
    }

    private static void checkIndependentGroups(List<Sample> samples, Pause pause) {
        int split = -1;
        for (int i = 1; i < samples.size(); ++i) {
            if (millis(samples.get(i).nanos - samples.get(i - 1).nanos) >= 120) {
                require(split < 0, "exactly two independent delayed particle groups");
                split = i;
            }
        }
        require(
            split >= 7 && split <= 9 && samples.size() - split >= 7 && samples.size() - split <= 9,
            "two 7..9 bursts");
        require(
            millis(samples.get(split).nanos - pause.lastStartNanos) >= EARLIEST_MILLIS,
            "second event keeps own delay");
    }

    @SubscribeEvent
    public void maidRendered(RenderMaidEvent event) {
        if (done || event.getMaid()
            .getEntityId() != entityId) return;
        if (observedEntityId != entityId) {
            observedEntityId = entityId;
            renderedFrames = 0;
        }
        if (event.getMaid()
            .getAnimatable()
            .getCurrentModel() != null) ++renderedFrames;
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END
            || screenshotSaved
            || scenarioIndex != 0
            || recorder == null
            || recorder.snapshot()
                .isEmpty())
            return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ScreenShotHelper
                .saveScreenshot(mc.mcDataDir, SCREENSHOT, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            require(
                Files.isRegularFile(
                    mc.mcDataDir.toPath()
                        .resolve("screenshots")
                        .resolve(SCREENSHOT)),
                "native screenshot file");
            screenshotSaved = true;
            record("screenshot=" + SCREENSHOT);
        } catch (Throwable failure) {
            finish(mc, failure);
        }
    }

    private static List<Long> sampleTimes(List<Sample> samples, long origin) {
        List<Long> result = new ArrayList<>();
        for (Sample sample : samples) result.add(millis(sample.nanos - origin));
        return result;
    }

    private void next(int nextPhase) {
        phase = nextPhase;
        phaseStartedNanos = System.nanoTime();
    }

    private void record(String line) {
        String tagged = "source=" + runSource + " " + line;
        evidence.add(tagged);
        System.out.println("MAID_HEAL_PARTICLE " + tagged);
    }

    private void releaseServer() {
        Pause pause = activePause;
        if (pause != null) pause.release.countDown();
    }

    private void finish(Minecraft mc, Throwable failure) {
        if (done) return;
        done = true;
        try {
            releaseServer();
            if (originalRenderer != null) mc.effectRenderer = originalRenderer;
            if (failure != null) {
                failure.printStackTrace();
                record(
                    "FAIL case=" + runCase
                        + " scenario="
                        + SCENARIOS[scenarioIndex]
                        + " phase="
                        + phase
                        + " "
                        + failure);
            } else {
                record(
                    "PASS case=" + runCase
                        + " scenarios="
                        + SCENARIOS.length
                        + " nativeNetwork=true nativeRenderer=true");
            }
            Files.write(
                mc.mcDataDir.toPath()
                    .resolve("observations.txt"),
                evidence,
                StandardCharsets.UTF_8);
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                failure == null ? "PASS" : "FAIL",
                StandardCharsets.UTF_8);
        } catch (Throwable reportingFailure) {
            reportingFailure.printStackTrace();
        } finally {
            // Release before shutdown even if saving evidence or restoring the renderer fails.
            releaseServer();
            mc.shutdown();
        }
    }

    private static long millis(long nanos) {
        return TimeUnit.NANOSECONDS.toMillis(nanos);
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private enum Scenario {

        STALL(1),
        SAME_TICK(2),
        SEPARATED(2),
        FULL_HEALTH(1),
        DEAD(1),
        REMOVED(1);

        private final int starts;

        Scenario(int starts) {
            this.starts = starts;
        }
    }

    private static final class Pause {

        private final int index;
        private final long startServerTick;
        private final int startEntityTick;
        private final long startedNanos = System.nanoTime();
        private final CountDownLatch release = new CountDownLatch(1);
        private volatile long lastStartNanos;
        private volatile int starts;
        private volatile boolean stalled;
        private volatile boolean finished;
        private volatile int endEntityTick;

        private Pause(int index, long serverTick, int entityTick) {
            this.index = index;
            this.startServerTick = serverTick;
            this.startEntityTick = entityTick;
        }
    }

    private static final class Sample {

        private final long nanos = System.nanoTime();
    }

    private static final class RecordingRenderer extends EffectRenderer {

        private final Thread clientThread = Thread.currentThread();
        private final List<Sample> samples = new ArrayList<>();
        private volatile String wrongThread;
        private EntityMaid target;

        private RecordingRenderer(World world, TextureManager textures) {
            super(world, textures);
        }

        private synchronized void begin(EntityMaid maid) {
            target = maid;
            samples.clear();
        }

        @Override
        public synchronized void addEffect(EntityFX particle) {
            if (target != null && particle instanceof EntitySpellParticleFX
                && Math.abs(particle.getRedColorF() - 0.9F) < 0.001F
                && Math.abs(particle.getGreenColorF() - 0.1F) < 0.001F
                && Math.abs(particle.getBlueColorF() - 0.1F) < 0.001F
                && Math.abs(particle.posX - target.posX) < 2.0D
                && Math.abs(particle.posY - target.posY) < 3.0D
                && Math.abs(particle.posZ - target.posZ) < 2.0D) {
                if (Thread.currentThread() != clientThread) wrongThread = Thread.currentThread()
                    .getName();
                samples.add(new Sample());
            }
            // Keep the actual native particle in the real rendered effect layers.
            super.addEffect(particle);
        }

        private synchronized List<Sample> snapshot() {
            return new ArrayList<>(samples);
        }
    }
}
