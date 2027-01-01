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

/** MIT. Real Forge 1.7.10 world ticks and navigation, without replacing the maid's navigator. */
@Mod(
    modid = "tlm_milk_reach_smoke",
    name = "Maid milk reachability smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidMilkReachabilitySmoke {

    private static final int START_TICK = 40;
    private static final int SETTLE_TICKS = 25;
    private static final int TIMEOUT_TICKS = 240;
    private static final double START_X = 30.5D;
    private static final double START_Y = 80.0D;
    private static final double START_Z = 32.5D;
    private final List<String> observations = new ArrayList<String>();
    private WorldServer world;
    private final List<ForgeChunkManager.Ticket> chunkTickets = new ArrayList<ForgeChunkManager.Ticket>();
    private EntityMaid maid;
    private EntityMaid rejectedMaid;
    private EntityCow nearCow;
    private EntityCow farCow;
    private EntityCow rejectedCow;
    private int serverTicks;
    private int scenarioTicks;
    private int startEntityTick;
    private long startWorldTick;
    private boolean started;
    private boolean done;
    private boolean actionStarted;
    private boolean registeredGoalChecked;
    private boolean sawPath;
    private String firstPath = "none";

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
        // Keep each ticket at 24 chunks, below Forge's default per-ticket limit of 25.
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
        buildPillar(34, 34);
        buildPillar(68, 34);
        maid = createMaid(START_X, START_Z);
        nearCow = createCow(34.5D, 83.0D, 34.5D);
        // Non-centred coordinates distinguish the canonical target cell from entity-path width offsets.
        farCow = createCow(38.1D, START_Y, 32.1D);
        rejectedMaid = createMaid(64.5D, START_Z);
        rejectedCow = createCow(68.5D, 83.0D, 34.5D);
        started = true;
        record(
            "START seed=" + Long.getLong("tlm.milk.reach.seed", 0L)
                + " case="
                + System.getProperty("tlm.milk.reach.case", "fixed")
                + " registeredTask="
                + maid.getTaskId());
    }

    private void buildPillar(int x, int z) {
        for (int y = 80; y <= 82; y++) world.setBlock(x, y, z, Blocks.stone);
    }

    private EntityMaid createMaid(double x, double z) {
        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(x, START_Y, z);
        probe.setSchedule(MaidSchedule.DAY);
        probe.setHomeMode(true);
        probe.setPickupEnabled(false);
        probe.setSitting(true);
        probe.getRNG()
            .setSeed(Long.getLong("tlm.milk.reach.seed", 0L));
        // Keep the registered task and all core safety goals; remove only unrelated random walking.
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            probe.tasks.taskEntries)) {
            if (entry.action instanceof EntityAIMaidAmbient) probe.tasks.removeTask(entry.action);
        }
        require(probe.setTask(TaskMilk.ID), "select registered milk task");
        probe.forceSpawn = true;
        require(world.spawnEntityInWorld(probe), "spawn real maid");
        return probe;
    }

    private EntityCow createCow(double x, double y, double z) {
        EntityCow cow = new EntityCow(world);
        cow.setPosition(x, y, z);
        cow.setGrowingAge(0);
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            cow.tasks.taskEntries)) {
            cow.tasks.removeTask(entry.action);
        }
        cow.forceSpawn = true;
        require(world.spawnEntityInWorld(cow), "spawn stationary adult cow");
        return cow;
    }

    private void startAction() {
        require(
            maid.onGround && nearCow.onGround && farCow.onGround && rejectedMaid.onGround && rejectedCow.onGround,
            "all native entities settle on their real support blocks");
        checkSearchChunks(maid);
        checkSearchChunks(rejectedMaid);
        List<EntityLivingBase> sensed = maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(Collections.<EntityLivingBase>emptyList());
        require(sensed.contains(nearCow) && sensed.contains(farCow), "real Brain sensor finds both candidates");
        require(sensed.indexOf(nearCow) < sensed.indexOf(farCow), "real Brain orders the nearer high cow first");
        require(maid.getDistanceSqToEntity(nearCow) < maid.getDistanceSqToEntity(farCow), "high cow is nearer");
        require(!nearCow.isChild() && !farCow.isChild(), "both candidates are adult cows");
        require(maid.isWithinHome(nearCow) && maid.isWithinHome(farCow), "both candidates are within the real home");
        require(
            maid.getEntitySenses()
                .canSee(nearCow)
                && maid.getEntitySenses()
                    .canSee(farCow),
            "both candidate cows are really visible");
        PathEntity nearPath = canonicalPath(maid, nearCow);
        PathEntity farPath = canonicalPath(maid, farCow);
        record(
            "PATH_PROBE maid=" + maid.posX
                + ","
                + maid.posY
                + ","
                + maid.posZ
                + " near="
                + nearCow.posX
                + ","
                + nearCow.posY
                + ","
                + nearCow.posZ
                + " far="
                + farCow.posX
                + ","
                + farCow.posY
                + ","
                + farCow.posZ
                + " range="
                + maid.getNavigator()
                    .getPathSearchRange()
                + " nearPath="
                + endpoint(nearPath)
                + " farPath="
                + endpoint(farPath)
                + " ground="
                + world
                    .getBlock(
                        MathHelper.floor_double(maid.posX),
                        MathHelper.floor_double(maid.boundingBox.minY) - 1,
                        MathHelper.floor_double(maid.posZ))
                    .getUnlocalizedName()
                + " width="
                + maid.width
                + " height="
                + maid.height);
        require(
            nearPath != null && nearPath.getFinalPathPoint() != null,
            "high cow produces a non-null native partial path");
        require(!endsAtCow(nearPath, nearCow), "partial path cannot reach the high cow's actual target cell");
        require(endsAtCow(farPath, farCow), "non-centred far cow has a complete canonical target-cell path");
        record(
            "GEOMETRY nearDistanceSq=" + maid.getDistanceSqToEntity(nearCow)
                + " farDistanceSq="
                + maid.getDistanceSqToEntity(farCow)
                + " visible=true nearPartial="
                + endpoint(nearPath)
                + " nearTarget="
                + targetCell(nearCow)
                + " farComplete="
                + endpoint(farPath)
                + " farTarget="
                + targetCell(farCow)
                + " actualBrain=true");
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.bucket));
        maid.setSitting(false);
        startEntityTick = maid.ticksExisted;
        startWorldTick = world.getTotalWorldTime();
        actionStarted = true;
        scenarioTicks = 0;
    }

    private static PathEntity canonicalPath(EntityMaid probe, EntityCow cow) {
        return probe.getNavigator()
            .getPathToXYZ(
                MathHelper.floor_double(cow.posX),
                MathHelper.floor_double(cow.boundingBox.minY),
                MathHelper.floor_double(cow.posZ));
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

    private static boolean endsAtCow(PathEntity path, EntityCow cow) {
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        return end != null && end.xCoord == MathHelper.floor_double(cow.posX)
            && end.yCoord == MathHelper.floor_double(cow.boundingBox.minY)
            && end.zCoord == MathHelper.floor_double(cow.posZ);
    }

    private void checkWorldProgress() {
        checkSearchChunks(maid);
        require(maid.isEntityAlive() && nearCow.isEntityAlive() && farCow.isEntityAlive(), "world probes stay alive");
        require(nearCow.posY > 82.99D, "unreachable cow stays on the high support");
        require(count(maid, Items.bucket) + count(maid, Items.milk_bucket) == 1, "exactly one bucket is conserved");
        if (!registeredGoalChecked && scenarioTicks >= 10) {
            boolean registered = false;
            for (EntityAITasks.EntityAITaskEntry entry : maid.tasks.taskEntries) {
                if (entry.action instanceof EntityAIMaidMilk) registered = true;
            }
            require(
                registered && maid.getBrain()
                    .getActivity() == MaidActivity.WORK,
                "production milk goal is registered in the actual WORK activity");
            registeredGoalChecked = true;
        }
        PathEntity active = maid.getNavigator()
            .getPath();
        if (!sawPath && active != null && active.getFinalPathPoint() != null) {
            sawPath = true;
            firstPath = endpoint(active);
            record("FIRST_WORLD_PATH tick=" + scenarioTicks + " endpoint=" + firstPath);
        }
        if (count(maid, Items.milk_bucket) == 1) {
            require(registeredGoalChecked && sawPath, "registered milk task used real native navigation");
            require(count(maid, Items.bucket) == 0, "successful milk consumes one empty bucket");
            require(maid.getDistanceSq(START_X, START_Y, START_Z) > 16.0D, "maid really traverses the ground");
            require(maid.getDistanceSqToEntity(farCow) < 4.0D, "milk arrives within strict real far-cow reach");
            require(maid.getDistanceSqToEntity(nearCow) >= 4.0D, "high cow cannot be the milk source");
            require(
                world.getTotalWorldTime() > startWorldTick && maid.ticksExisted > startEntityTick,
                "actual world and entity ticks advanced");
            record(
                "WORLD_PASS ticks=" + scenarioTicks
                    + " worldTickDelta="
                    + (world.getTotalWorldTime() - startWorldTick)
                    + " entityTickDelta="
                    + (maid.ticksExisted - startEntityTick)
                    + " firstPath="
                    + firstPath
                    + " milk=1 bucket=0 farDistanceSq="
                    + maid.getDistanceSqToEntity(farCow)
                    + " position="
                    + maid.posX
                    + ","
                    + maid.posY
                    + ","
                    + maid.posZ);
            checkOnlyUnreachable();
            finish(null);
            return;
        }
        require(
            scenarioTicks < TIMEOUT_TICKS,
            "near unreachable cow must not block reachable farther cow; tick=" + scenarioTicks
                + " milk="
                + count(maid, Items.milk_bucket)
                + " bucket="
                + count(maid, Items.bucket)
                + " firstPath="
                + firstPath
                + " activePath="
                + endpoint(active)
                + " position="
                + maid.posX
                + ","
                + maid.posY
                + ","
                + maid.posZ);
    }

    private void checkOnlyUnreachable() {
        List<EntityLivingBase> sensed = rejectedMaid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(Collections.<EntityLivingBase>emptyList());
        require(sensed.contains(rejectedCow) && !sensed.contains(farCow), "isolated real sensor sees only local cow");
        require(
            rejectedMaid.getEntitySenses()
                .canSee(rejectedCow) && rejectedMaid.isWithinHome(rejectedCow),
            "only unreachable cow satisfies visibility and home filters");
        PathEntity path = canonicalPath(rejectedMaid, rejectedCow);
        require(path != null && !endsAtCow(path, rejectedCow), "only-cow geometry also returns a partial path");
        rejectedMaid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.bucket));
        // This isolated start-condition check deliberately does not manually drive AI or movement.
        EntityAIMaidMilk goal = new EntityAIMaidMilk(rejectedMaid);
        require(!goal.shouldExecute(), "milk start rejects a list containing only an unreachable cow");
        require(
            count(rejectedMaid, Items.bucket) == 1 && count(rejectedMaid, Items.milk_bucket) == 0,
            "unreachable-only refusal keeps the bucket unchanged");
        goal.resetTask();
        record(
            "ONLY_UNREACHABLE_PASS directShouldExecute=true visible=true partial=" + endpoint(path)
                + " target="
                + targetCell(rejectedCow)
                + " started=false bucket=1 milk=0");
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
                if (scenarioTicks >= SETTLE_TICKS) startAction();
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

    private static String targetCell(EntityCow cow) {
        return MathHelper.floor_double(cow.posX) + ","
            + MathHelper.floor_double(cow.boundingBox.minY)
            + ","
            + MathHelper.floor_double(cow.posZ);
    }

    private static String endpoint(PathEntity path) {
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        return end == null ? "none" : end.xCoord + "," + end.yCoord + "," + end.zCoord;
    }

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_MILK_REACH " + line);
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
            if (failure == null)
                record("PASS registeredTask=true actualWorldTicks=true nativeNavigation=true scenarios=2");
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
