package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAmbient;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidMilk;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.task.TaskMilk;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. A real damage/death transition between native Brain sensing and world-scheduled milk work. */
@Mod(
    modid = "tlm_milk_liveness_smoke",
    name = "Maid milk liveness smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidMilkLivenessSmoke {

    private static final int START_TICK = 40;
    private static final int SETTLE_TICKS = 25;
    private static final int TIMEOUT_TICKS = 240;
    private static final double START_X = 30.5D;
    private static final double START_Y = 80.0D;
    private static final double START_Z = 32.5D;
    private final List<String> observations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> chunkTickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private EntityMaid rejectedMaid;
    private EntityCow nearCow;
    private EntityCow farCow;
    private EntityCow rejectedCow;
    private List<EntityLivingBase> startSnapshot;
    private int serverTicks;
    private int scenarioTicks;
    private int startEntityTick;
    private long startWorldTick;
    private boolean started;
    private boolean done;
    private boolean actionStarted;
    private boolean sawFarPath;
    private boolean onlyDyingStarted;
    private String expectedFarPath;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (tickets, loadedWorld) -> {
                for (ForgeChunkManager.Ticket ticket : tickets) ForgeChunkManager.releaseTicket(ticket);
            });
    }

    private void setup() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000L);
        // Hodgepodge checks the entire search box, including the entity-navigation +16 margin.
        // Each ticket holds 24 chunks, below Forge's default per-ticket limit of 25.
        for (int group = 0; group < 2; group++) {
            ForgeChunkManager.Ticket ticket = ForgeChunkManager
                .requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
            require(ticket != null, "force-loaded fixture search-box chunks");
            chunkTickets.add(ticket);
            for (int x = -1 + group * 4; x <= 2 + group * 4; x++) {
                for (int z = -1; z <= 4; z++) {
                    world.theChunkProviderServer.loadChunk(x, z);
                    ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(x, z));
                }
            }
        }
        for (int x = 27; x <= 74; x++) {
            for (int z = 27; z <= 40; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                for (int y = 80; y <= 86; y++) world.setBlock(x, y, z, Blocks.air);
            }
        }
        maid = createMaid(START_X, START_Z);
        nearCow = createCow(32.1D, START_Z);
        farCow = createCow(38.1D, 32.1D);
        rejectedMaid = createMaid(64.5D, START_Z);
        rejectedCow = createCow(66.1D, START_Z);
        started = true;
        record(
            "START seed=" + Long.getLong("tlm.milk.liveness.seed", 0L)
                + " case="
                + System.getProperty("tlm.milk.liveness.case", "fixed")
                + " registeredTask="
                + maid.getTaskId());
    }

    private EntityMaid createMaid(double x, double z) {
        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(x, START_Y, z);
        probe.setSchedule(MaidSchedule.DAY);
        probe.setHomeMode(true);
        probe.setPickupEnabled(false);
        probe.setSitting(true);
        probe.getRNG()
            .setSeed(Long.getLong("tlm.milk.liveness.seed", 0L));
        // Keep registered work and core safety goals; remove only unrelated random walking.
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            probe.tasks.taskEntries)) {
            if (entry.action instanceof EntityAIMaidAmbient) probe.tasks.removeTask(entry.action);
        }
        require(probe.setTask(TaskMilk.ID), "select registered milk task");
        probe.forceSpawn = true;
        require(world.spawnEntityInWorld(probe), "spawn real maid");
        return probe;
    }

    private EntityCow createCow(double x, double z) {
        EntityCow cow = new EntityCow(world);
        cow.setPosition(x, START_Y, z);
        cow.setGrowingAge(0);
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            cow.tasks.taskEntries)) {
            cow.tasks.removeTask(entry.action);
        }
        cow.forceSpawn = true;
        require(world.spawnEntityInWorld(cow), "spawn stationary adult cow");
        return cow;
    }

    private static List<EntityLivingBase> sensed(EntityMaid probe) {
        return probe.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(Collections.<EntityLivingBase>emptyList());
    }

    private void startAction() {
        require(
            maid.onGround && nearCow.onGround && farCow.onGround && rejectedMaid.onGround && rejectedCow.onGround,
            "all native entities settle on the real stone floor");
        checkSearchChunks(maid);
        checkSearchChunks(rejectedMaid);
        startSnapshot = sensed(maid);
        require(startSnapshot.contains(nearCow) && startSnapshot.contains(farCow), "real Brain sensor finds both cows");
        require(
            startSnapshot.indexOf(nearCow) < startSnapshot.indexOf(farCow),
            "near cow precedes far cow in real memory");
        require(
            maid.getDistanceSqToEntity(nearCow) < 4.0D && maid.getDistanceSqToEntity(farCow) > 36.0D,
            "near cow is already in strict milk reach and far cow requires walking");
        checkCandidate(maid, nearCow);
        checkCandidate(maid, farCow);
        PathEntity farEntityPath = maid.getNavigator()
            .getPathToEntityLiving(farCow);
        expectedFarPath = endpoint(farEntityPath);
        require(!"none".equals(expectedFarPath), "real entity-follow path exists for far cow");
        record(
            "GEOMETRY nearDistanceSq=" + maid.getDistanceSqToEntity(nearCow)
                + " farDistanceSq="
                + maid.getDistanceSqToEntity(farCow)
                + " nearComplete="
                + endpoint(canonicalPath(maid, nearCow))
                + " farComplete="
                + endpoint(canonicalPath(maid, farCow))
                + " expectedFarEntityPath="
                + expectedFarPath
                + " sensorPhase="
                + Math.floorMod(maid.ticksExisted + maid.getEntityId(), 20));
        killNaturally(nearCow);
        require(
            sensed(maid) == startSnapshot && startSnapshot.contains(nearCow),
            "damage leaves the same real Brain snapshot holding the dying near cow");
        record(
            "DEATH_TRANSITION health=" + nearCow.getHealth()
                + " isDead="
                + nearCow.isDead
                + " alive="
                + nearCow.isEntityAlive()
                + " deathTime="
                + nearCow.deathTime
                + " sameSnapshot=true");
        prepareOnlyDyingContract();
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.bucket));
        maid.setSitting(false);
        startEntityTick = maid.ticksExisted;
        startWorldTick = world.getTotalWorldTime();
        actionStarted = true;
        scenarioTicks = 0;
    }

    private void checkCandidate(EntityMaid probe, EntityCow cow) {
        require(cow.isEntityAlive() && !cow.isChild(), "candidate is an adult live cow before damage");
        require(
            probe.isWithinHome(cow) && probe.getEntitySenses()
                .canSee(cow),
            "candidate satisfies home and visibility");
        PathPoint end = canonicalPath(probe, cow).getFinalPathPoint();
        require(
            end != null && end.xCoord == MathHelper.floor_double(cow.posX)
                && end.yCoord == MathHelper.floor_double(cow.boundingBox.minY)
                && end.zCoord == MathHelper.floor_double(cow.posZ),
            "candidate has a complete canonical target-cell path");
    }

    private static void killNaturally(EntityCow cow) {
        require(cow.attackEntityFrom(DamageSource.generic, 1000.0F), "real lethal damage is accepted");
        require(
            cow.getHealth() <= 0.0F && !cow.isDead && !cow.isEntityAlive() && cow.deathTime == 0,
            "native death starts before removal without hand-editing death fields");
    }

    private void prepareOnlyDyingContract() {
        List<EntityLivingBase> snapshot = sensed(rejectedMaid);
        int cows = 0;
        for (EntityLivingBase entity : snapshot) if (entity instanceof EntityCow) cows++;
        require(cows == 1 && snapshot.contains(rejectedCow), "isolated real sensor sees only its local cow");
        checkCandidate(rejectedMaid, rejectedCow);
        killNaturally(rejectedCow);
        require(sensed(rejectedMaid) == snapshot, "isolated snapshot is unchanged after lethal damage");
        rejectedMaid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.bucket));
        // Separate direct start-condition contract, not a manually driven world-scheduled task.
        EntityAIMaidMilk goal = new EntityAIMaidMilk(rejectedMaid);
        onlyDyingStarted = goal.shouldExecute();
        goal.resetTask();
        require(
            count(rejectedMaid, Items.bucket) == 1 && count(rejectedMaid, Items.milk_bucket) == 0,
            "direct start-condition probe does not consume any bucket");
        record(
            "ONLY_DYING_PROBE directShouldExecute=true started=" + onlyDyingStarted
                + " health="
                + rejectedCow.getHealth()
                + " isDead="
                + rejectedCow.isDead
                + " bucket=1 milk=0");
    }

    private static PathEntity canonicalPath(EntityMaid probe, EntityCow cow) {
        PathEntity path = probe.getNavigator()
            .getPathToXYZ(
                MathHelper.floor_double(cow.posX),
                MathHelper.floor_double(cow.boundingBox.minY),
                MathHelper.floor_double(cow.posZ));
        require(path != null, "native canonical path is non-null");
        return path;
    }

    private void checkSearchChunks(EntityMaid probe) {
        int x = MathHelper.floor_double(probe.posX);
        int y = MathHelper.floor_double(probe.posY + 1.0D);
        int z = MathHelper.floor_double(probe.posZ);
        int margin = (int) (probe.getNavigator()
            .getPathSearchRange() + 16.0F);
        require(
            world.checkChunksExist(x - margin, y - margin, z - margin, x + margin, y + margin, z + margin),
            "full Hodgepodge entity/XYZ navigation search boxes are loaded");
    }

    private void checkWorldProgress() {
        checkSearchChunks(maid);
        require(maid.isEntityAlive() && farCow.isEntityAlive(), "maid and live target remain alive");
        require(!nearCow.isEntityAlive(), "near cow remains dead throughout native removal");
        boolean registered = false;
        for (EntityAITasks.EntityAITaskEntry entry : maid.tasks.taskEntries) {
            if (entry.action instanceof EntityAIMaidMilk) registered = true;
        }
        require(
            registered && maid.getBrain()
                .getActivity() == MaidActivity.WORK,
            "production milk goal is registered in WORK");
        require(count(maid, Items.bucket) + count(maid, Items.milk_bucket) == 1, "exactly one bucket is conserved");
        PathEntity active = maid.getNavigator()
            .getPath();
        if (!sawFarPath && active != null && active.getFinalPathPoint() != null) {
            record(
                "FIRST_WORLD_PATH tick=" + scenarioTicks
                    + " endpoint="
                    + endpoint(active)
                    + " deathTime="
                    + nearCow.deathTime
                    + " sameSnapshot="
                    + (sensed(maid) == startSnapshot));
            require(
                sensed(maid) == startSnapshot && startSnapshot.contains(nearCow),
                "first selection precedes real sensor refresh");
            require(
                !nearCow.isDead && nearCow.deathTime > 0 && nearCow.deathTime < 20,
                "first selection occurs in native death window");
            require(
                expectedFarPath.equals(endpoint(active)),
                "first world path follows far live cow rather than dying near cow");
            sawFarPath = true;
        }
        if (count(maid, Items.milk_bucket) == 1) {
            record(
                "MILK_OBSERVED tick=" + scenarioTicks
                    + " farDistanceSq="
                    + maid.getDistanceSqToEntity(farCow)
                    + " nearHealth="
                    + nearCow.getHealth()
                    + " nearIsDead="
                    + nearCow.isDead
                    + " nearDeathTime="
                    + nearCow.deathTime
                    + " sameSnapshot="
                    + (sensed(maid) == startSnapshot));
            if (!sawFarPath) {
                require(
                    sensed(maid) == startSnapshot && startSnapshot.contains(nearCow),
                    "immediate milk precedes real sensor refresh");
                require(
                    !nearCow.isDead && nearCow.deathTime > 0 && nearCow.deathTime < 20,
                    "immediate milk occurs in native death window");
            }
            require(
                maid.getDistanceSqToEntity(farCow) < 4.0D,
                "dying cow must not produce milk while live cow is out of reach");
            require(
                sawFarPath && count(maid, Items.bucket) == 0,
                "registered milk task used native navigation and one bucket");
            require(maid.getDistanceSq(START_X, START_Y, START_Z) > 16.0D, "maid actually traverses the stone floor");
            require(
                world.getTotalWorldTime() > startWorldTick && maid.ticksExisted > startEntityTick,
                "world and entity ticks advance");
            require(!onlyDyingStarted, "direct start rejects a real snapshot containing only a dying cow");
            record("ONLY_DYING_PASS directShouldExecute=true started=false bucket=1 milk=0");
            record(
                "WORLD_PASS ticks=" + scenarioTicks
                    + " worldTickDelta="
                    + (world.getTotalWorldTime() - startWorldTick)
                    + " entityTickDelta="
                    + (maid.ticksExisted - startEntityTick)
                    + " milk=1 bucket=0 position="
                    + maid.posX
                    + ","
                    + maid.posY
                    + ","
                    + maid.posZ);
            finish(null);
            return;
        }
        require(
            sawFarPath || scenarioTicks < 19,
            "registered goal selects live cow before the next sensor refresh or corpse removal");
        require(
            scenarioTicks < TIMEOUT_TICKS,
            "live cow must be milked before timeout; tick=" + scenarioTicks
                + " activePath="
                + endpoint(active)
                + " position="
                + maid.posX
                + ","
                + maid.posY
                + ","
                + maid.posZ);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            serverTicks++;
            if (!started) {
                if (serverTicks == START_TICK) setup();
                return;
            }
            scenarioTicks++;
            if (!actionStarted) {
                require(scenarioTicks < 65, "settled maid reaches a fresh real Brain sensor phase");
                if (scenarioTicks >= SETTLE_TICKS && Math.floorMod(maid.ticksExisted + maid.getEntityId(), 20) == 0)
                    startAction();
                return;
            }
            checkWorldProgress();
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private static int count(EntityMaid probe, Item item) {
        int total = 0;
        for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = probe.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) total += stack.stackSize;
        }
        return total;
    }

    private static String endpoint(PathEntity path) {
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        return end == null ? "none" : end.xCoord + "," + end.yCoord + "," + end.zCoord;
    }

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_MILK_LIVENESS " + line);
    }

    private void finish(Throwable failure) {
        if (done) return;
        done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL tick=" + scenarioTicks + " " + failure);
        }
        try {
            if (maid != null) maid.setDead();
            if (rejectedMaid != null) rejectedMaid.setDead();
            if (nearCow != null) nearCow.setDead();
            if (farCow != null) farCow.setDead();
            if (rejectedCow != null) rejectedCow.setDead();
            for (ForgeChunkManager.Ticket ticket : chunkTickets) ForgeChunkManager.releaseTicket(ticket);
            if (failure == null) record(
                "PASS registeredTask=true actualWorldTicks=true nativeNavigation=true realDeath=true scenarios=2");
            Files.write(Paths.get("observations.txt"), observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable cleanupFailure) {
            cleanupFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
