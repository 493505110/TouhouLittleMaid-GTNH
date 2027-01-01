package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAmbient;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidEdible;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockAction;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidPathFindingBFS;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real-world regression for the upstream maid follow-range attribute and native routing. */
@Mod(
    modid = "tlm_path_range_smoke",
    name = "Maid path range smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPathRangeSmoke {

    private static final int START_TICK = 40;
    private static final int SETTLE_TICKS = 25;
    private static final int TIMEOUT_TICKS = 600;
    private static final int X = 60;
    private static final int Y = 80;
    private static final int Z = 24;
    private static final int TARGET_Z = Z + 4;

    private final List<String> observations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> chunkTickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private EntityAIMaidEdible goal;
    private int serverTicks;
    private int scenarioTicks;
    private int initialFavorability;
    private int consumeCalls;
    private long startWorldTick;
    private int startEntityTick;
    private double largestHorizontalDisplacement;
    private boolean started;
    private boolean actionStarted;
    private boolean navigationStarted;
    private boolean predicateMatched;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MaidEdibleBlockManager.register(new DetourEdible());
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
        GeneralConfig.maidWorkRange = 24;
        forceSearchChunks();
        buildDetour();

        maid = new EntityMaid(world);
        maid.setPosition(X + 0.5D, Y, Z + 0.5D);
        maid.setTamed(true);
        maid.setFavorability(64);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setPickupEnabled(false);
        maid.setSitting(true);
        maid.setSchedulePoint("work", X, Y, Z);
        maid.setSchedulePoint("idle", X, Y, Z);
        maid.setSchedulePoint("rest", X, Y, Z);
        maid.setScheduleDimension(world.provider.dimensionId);
        maid.setScheduleConfigured(true);
        maid.setHomeMode(true);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.path.range.seed", 0L));
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            if (entry.action instanceof EntityAIMaidAmbient) maid.tasks.removeTask(entry.action);
            if (entry.action instanceof EntityAIMaidEdible) {
                require(goal == null, "exactly one registered production edible goal");
                goal = (EntityAIMaidEdible) entry.action;
            }
        }
        require(goal != null, "retain registered production edible goal");
        require(maid.setTask(TaskIdle.ID), "select quiet idle task");
        maid.forceSpawn = true;
        require(world.spawnEntityInWorld(maid), "spawn actual home-mode maid south of the long wall");
        require(world.setBlock(X, Y, TARGET_Z, Blocks.melon_block), "place food north of the long wall");
        started = true;
        record("START seed=" + Long.getLong("tlm.path.range.seed", 0L) + " nativeWorld=true");
    }

    private void forceSearchChunks() {
        // Conservatively cover both Hodgepodge entry points with range+16, including the complete detour.
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        for (int chunkX = -3; chunkX <= 10; chunkX++) {
            for (int chunkZ = -6; chunkZ <= 8; chunkZ++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate complete native search-area chunk ticket");
                    chunkTickets.add(ticket);
                    held = 0;
                }
                world.theChunkProviderServer.loadChunk(chunkX, chunkZ);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(chunkX, chunkZ));
                held++;
            }
        }
    }

    private void buildDetour() {
        for (int blockX = 30; blockX <= 112; blockX++) {
            for (int blockZ = 12; blockZ <= 40; blockZ++) {
                world.setBlock(blockX, Y - 1, blockZ, Blocks.stone);
                for (int blockY = Y; blockY <= Y + 6; blockY++) world.setBlock(blockX, blockY, blockZ, Blocks.air);
            }
        }
        // Every initially available step is farther from the target. A 16-block target sphere cannot pass either end.
        for (int blockX = X - 18; blockX <= X + 18; blockX++) {
            for (int blockY = Y; blockY <= Y + 3; blockY++) world.setBlock(blockX, blockY, Z + 1, Blocks.stone);
        }
    }

    private void startAction() {
        require(maid.onGround, "maid settles on native floor collision");
        require(maid.isHomeMode() && maid.hasHome(), "maid keeps its scheduled home restriction");
        require(
            maid.getBrain()
                .getActivity() == MaidActivity.RIDE_WORK,
            "prepare in seated WORK");
        checkSearchChunks();
        boolean reachable = new MaidPathFindingBFS(maid).canReachEdible(X, Y, TARGET_Z);
        PathEntity direct = maid.getNavigator()
            .getPathToXYZ(X + 0.5D, Y, TARGET_Z + 0.5D);
        record(
            "DETOUR_DIAGNOSTIC range=" + maid.getNavigator()
                .getPathSearchRange() + " bfsReachable=" + reachable + " nativeRoute=" + endpoint(direct));
        require(reachable, "shared arrival map reaches the food by going around the long wall");
        // Preserve the old native-null failure as the baseline; attribute assertions deliberately follow this check.
        require(reaches(direct, X, Y, TARGET_Z), "native route reaches the food after the long detour");
        require(hasDetour(direct), "complete native route passes an end of the thirty-seven-block wall");
        require(
            maid.getEntityAttribute(SharedMonsterAttributes.followRange)
                .getBaseValue() == 64.0D,
            "new maid uses the upstream follow-range base value of sixty-four");
        require(
            maid.getNavigator()
                .getPathSearchRange() == 64.0F,
            "native navigator observes the sixty-four-block attribute");
        record(
            "DEFAULT_RANGE_AND_DETOUR PASS base=64 nativeRange=64 routeEnd=" + endpoint(direct)
                + " nodes="
                + direct.getCurrentPathLength());
        checkEntityRoute();
        checkCustomNbt();
        initialFavorability = maid.getFavorability();
        startWorldTick = world.getTotalWorldTime();
        startEntityTick = maid.ticksExisted;
        scenarioTicks = 0;
        maid.getBrain()
            .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
        maid.setSitting(false);
        actionStarted = true;
        record("ACTION_START productionGoal=true nativeScheduler=true");
    }

    private void checkSearchChunks() {
        int margin = MathHelper.ceiling_float_int(
            maid.getNavigator()
                .getPathSearchRange() + 16.0F);
        require(
            world.checkChunksExist(X - margin, Y + 1 - margin, Z - margin, X + margin, Y + 1 + margin, Z + margin),
            "complete initial native navigation cache box is loaded");
    }

    private void checkEntityRoute() {
        maid.setHomeMode(false);
        require(!maid.hasHome(), "entity-target probe has no home restriction");
        EntityCow target = new EntityCow(world);
        target.setPosition(X + 40.5D, Y, Z + 0.5D);
        PathEntity route = maid.getNavigator()
            .getPathToEntityLiving(target);
        require(reaches(route, X + 40, Y, Z), "native entity-target route reaches a cow forty blocks away");
        record("REMOTE_ENTITY_ROUTE PASS nativeEntityTarget=true distance=40 routeEnd=" + endpoint(route));
        maid.setHomeMode(true);
        require(maid.hasHome(), "restore the configured home before production edible movement");
    }

    private void checkCustomNbt() {
        EntityMaid defaultSource = new EntityMaid(world);
        EntityMaid defaultRestored = restore(save(defaultSource));
        requireRange(defaultRestored, 64.0D, 64.0D, "default attribute NBT round trip");
        record("DEFAULT_ATTRIBUTE_NBT PASS savedBase=64 restoredBase=64 nativeRange=64");

        EntityMaid source = new EntityMaid(world);
        source.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(32.0D);
        requireRange(restore(save(source)), 32.0D, 32.0D, "custom attribute NBT round trip");
        record("CUSTOM_ATTRIBUTE_NBT PASS savedBase=32 restoredBase=32 nativeRange=32");

        EntityMaid legacy = new EntityMaid(world);
        legacy.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(16.0D);
        legacy.getEntityAttribute(SharedMonsterAttributes.followRange)
            .applyModifier(new AttributeModifier(new UUID(0L, 1L), "path range smoke persistent modifier", 16.0D, 0));
        requireRange(restore(save(legacy)), 16.0D, 32.0D, "saved legacy base and modifier NBT round trip");
        record("LEGACY_BASE_AND_MODIFIER_NBT PASS savedBase=16 restoredBase=16 modifier=16 nativeRange=32");

        NBTTagCompound noAttributes = save(defaultSource);
        noAttributes.removeTag("Attributes");
        requireRange(restore(noAttributes), 64.0D, 64.0D, "missing Attributes list retains constructor defaults");
        record("MISSING_ATTRIBUTES_NBT PASS restoredBase=64 nativeRange=64");

        NBTTagCompound noFollowRange = save(defaultSource);
        NBTTagList attributes = noFollowRange.getTagList("Attributes", 10);
        boolean removed = false;
        for (int index = attributes.tagCount() - 1; index >= 0; index--) {
            if (attributes.getCompoundTagAt(index)
                .getString("Name")
                .equals(SharedMonsterAttributes.followRange.getAttributeUnlocalizedName())) {
                attributes.removeTag(index);
                removed = true;
            }
        }
        require(removed && attributes.tagCount() > 0, "remove only the saved follow-range attribute");
        requireRange(restore(noFollowRange), 64.0D, 64.0D, "missing follow-range item retains constructor default");
        record("MISSING_FOLLOW_RANGE_NBT PASS otherAttributesRetained=true restoredBase=64 nativeRange=64");
    }

    private static NBTTagCompound save(EntityMaid source) {
        NBTTagCompound saved = new NBTTagCompound();
        source.writeEntityToNBT(saved);
        return saved;
    }

    private EntityMaid restore(NBTTagCompound saved) {
        EntityMaid restored = new EntityMaid(world);
        restored.readEntityFromNBT(saved);
        return restored;
    }

    private static void requireRange(EntityMaid candidate, double base, double effective, String label) {
        require(
            candidate.getEntityAttribute(SharedMonsterAttributes.followRange)
                .getBaseValue() == base,
            label + " preserves the intended base");
        require(
            candidate.getEntityAttribute(SharedMonsterAttributes.followRange)
                .getAttributeValue() == effective,
            label + " preserves the effective attribute value");
        require(
            candidate.getNavigator()
                .getPathSearchRange() == (float) effective,
            label + " keeps the navigator connected to the restored attribute");
    }

    private void checkMovement() {
        double dx = maid.posX - (X + 0.5D);
        double dz = maid.posZ - (Z + 0.5D);
        largestHorizontalDisplacement = Math.max(largestHorizontalDisplacement, Math.sqrt(dx * dx + dz * dz));
        if (!navigationStarted && !maid.getNavigator()
            .noPath()) {
            require(predicateMatched, "registered goal selected the actual edible block before starting navigation");
            require(goal.continueExecuting(), "production edible goal continues while its detour route is active");
            PathEntity route = maid.getNavigator()
                .getPath();
            require(
                reaches(route, X, Y, TARGET_Z) && hasDetour(route),
                "production goal starts the full native detour");
            require(
                consumeCalls == 0 && world.getBlock(X, Y, TARGET_Z) == Blocks.melon_block,
                "distant food remains until actual arrival");
            navigationStarted = true;
            record("PRODUCTION_ROUTE_STARTED PASS nativeNavigation=true routeEnd=" + endpoint(route));
        }
        if (consumeCalls > 0) {
            require(navigationStarted, "real native navigation starts before consumption");
            require(consumeCalls == 1 && world.isAirBlock(X, Y, TARGET_Z), "arrival consumes the food exactly once");
            require(largestHorizontalDisplacement > 18.0D, "actual maid walks around a wall end");
            require(
                maid.getFavorability() == initialFavorability + 1,
                "successful consumption grants exactly one reward");
            require(
                !goal.continueExecuting() && maid.getNavigator()
                    .noPath(),
                "successful use clears the goal and route");
            require(world.getTotalWorldTime() - startWorldTick == scenarioTicks, "actual world tick count advances");
            require(
                maid.ticksExisted - startEntityTick == scenarioTicks,
                "actual entity ticks match the observed world ticks");
            record(
                "PRODUCTION_DETOUR_CONSUMPTION PASS consumed=1 maxHorizontalDisplacement="
                    + largestHorizontalDisplacement
                    + " nativeNavigation=true");
            record(
                "WORLD_PASS nativeWorld=true productionGoal=true nativeScheduler=true nativeNavigation=true probes=8"
                    + " worldTickDelta="
                    + scenarioTicks);
            finish(null);
            return;
        }
        require(scenarioTicks < TIMEOUT_TICKS, "registered edible goal completes its native detour before timeout");
    }

    private static boolean reaches(PathEntity route, int x, int y, int z) {
        PathPoint end = route == null ? null : route.getFinalPathPoint();
        return end != null && Math.abs(end.xCoord - x) <= 1
            && Math.abs(end.yCoord - y) <= 1
            && Math.abs(end.zCoord - z) <= 1;
    }

    private static boolean hasDetour(PathEntity route) {
        if (route == null) return false;
        for (int index = 0; index < route.getCurrentPathLength(); index++) {
            if (Math.abs(route.getPathPointFromIndex(index).xCoord - X) >= 19) return true;
        }
        return false;
    }

    private static String endpoint(PathEntity route) {
        PathPoint end = route == null ? null : route.getFinalPathPoint();
        return end == null ? "null" : end.xCoord + "," + end.yCoord + "," + end.zCoord;
    }

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_PATH_RANGE " + line);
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
            for (ForgeChunkManager.Ticket ticket : chunkTickets) ForgeChunkManager.releaseTicket(ticket);
            if (failure == null) record("PASS actualWorld=true productionGoal=true nativeNavigation=true probes=8");
            Files.write(Paths.get("observations.txt"), observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable cleanupFailure) {
            cleanupFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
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
            checkMovement();
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private final class DetourEdible implements IMaidEdibleBlock {

        @Override
        public boolean shouldMoveTo(EntityMaid candidate, int x, int y, int z, Block block, int metadata) {
            boolean matches = candidate == maid && x == X && y == Y && z == TARGET_Z && block == Blocks.melon_block;
            if (matches) predicateMatched = true;
            return matches;
        }

        @Override
        public int getFavorabilityPoints(EntityMaid candidate, int x, int y, int z, Block block, int metadata) {
            return 1;
        }

        @Override
        public boolean consume(EntityMaid candidate, int x, int y, int z, Block block, int metadata) {
            require(
                candidate == maid && x == X && y == Y && z == TARGET_Z && block == Blocks.melon_block,
                "consume the expected real food block");
            require(
                candidate.getDistanceSq(X + 0.5D, Y + 0.5D, TARGET_Z + 0.5D) <= 4.0D,
                "actual native movement reaches interaction distance before the callback");
            consumeCalls++;
            return world.setBlockToAir(x, y, z);
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
