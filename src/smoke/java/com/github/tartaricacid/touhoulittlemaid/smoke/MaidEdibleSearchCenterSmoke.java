package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.util.FakePlayer;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAmbient;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidEdible;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockAction;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real-world regression for upstream edible-block search-center selection. */
@Mod(
    modid = "tlm_edible_search_center_smoke",
    name = "Maid edible search center smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidEdibleSearchCenterSmoke {

    private static final int START_TICK = 40;
    private static final int SETTLE_TICKS = 25;
    private static final int TIMEOUT_TICKS = 50;
    private static final int CHECK_INTERVAL = 45 * 20;
    private static final int Y = 80;
    private static final int Z = 24;
    private static final int HOME_RADIUS = 18;
    private static final int INITIAL_HOME_X = 60;
    private static final int IDLE_HOME_X = INITIAL_HOME_X + 12;
    private static final int IDLE_TARGET_X = IDLE_HOME_X + 4;
    private static final int WORK_AFTER_IDLE_TARGET_X = INITIAL_HOME_X + 10;
    private static final int MOVED_HOME_X = 100;
    private static final int MAID_X = 53;

    private final List<String> observations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> chunkTickets = new ArrayList<ForgeChunkManager.Ticket>();
    private final SearchEdible edible = new SearchEdible();
    private WorldServer world;
    private EntityMaid maid;
    private EntityAIMaidEdible goal;
    private FakePlayer owner;
    private int serverTicks;
    private int scenarioTicks;
    private boolean started;
    private boolean actionStarted;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MaidEdibleBlockManager.register(this.edible);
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
        GeneralConfig.maidWorkRange = HOME_RADIUS;
        GeneralConfig.maidIdleRange = 6;
        forceSearchChunks();
        buildFloor();

        maid = new EntityMaid(world);
        maid.setPosition(MAID_X + 0.75D, Y, Z + 0.5D);
        maid.setTamed(true);
        maid.setFavorability(64);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setPickupEnabled(false);
        maid.setSitting(true);
        maid.setSchedulePoint("work", INITIAL_HOME_X, Y, Z);
        maid.setSchedulePoint("idle", INITIAL_HOME_X, Y, Z);
        maid.setSchedulePoint("rest", INITIAL_HOME_X, Y, Z);
        maid.setScheduleDimension(world.provider.dimensionId);
        maid.setScheduleConfigured(true);
        maid.setHomeMode(true);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.edible.search.center.seed", 0L));
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            if (entry.action instanceof EntityAIMaidAmbient) maid.tasks.removeTask(entry.action);
        }
        require(maid.setTask(TaskIdle.ID), "maid selects quiet idle task");
        maid.forceSpawn = true;
        require(world.spawnEntityInWorld(maid), "spawn real home-mode maid");
        goal = findRegisteredGoal(maid);
        require(goal != null, "find registered production edible goal");
        maid.tasks.removeTask(goal);

        require(world.setBlock(INITIAL_HOME_X + 4, Y, Z, Blocks.melon_block), "place initial home-centered edible");
        started = true;
        record(
            "START seed=" + Long.getLong("tlm.edible.search.center.seed", 0L)
                + " case="
                + System.getProperty("tlm.edible.search.center.case", "fixed"));
    }

    private void forceSearchChunks() {
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        // Include 64+16 around both the initial and moved-home fixture positions.
        for (int chunkX = -3; chunkX <= 12; chunkX++) {
            for (int chunkZ = -4; chunkZ <= 6; chunkZ++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate search-area chunk ticket");
                    chunkTickets.add(ticket);
                    held = 0;
                }
                world.theChunkProviderServer.loadChunk(chunkX, chunkZ);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(chunkX, chunkZ));
                held++;
            }
        }
    }

    private void buildFloor() {
        for (int x = 40; x <= 120; x++) {
            for (int z = Z - 6; z <= Z + 6; z++) {
                world.setBlock(x, Y - 1, z, Blocks.stone);
                for (int y = Y; y <= Y + 5; y++) world.setBlock(x, y, z, Blocks.air);
            }
        }
    }

    private static EntityAIMaidEdible findRegisteredGoal(EntityMaid maid) {
        EntityAIMaidEdible found = null;
        for (EntityAITasks.EntityAITaskEntry entry : maid.tasks.taskEntries) {
            if (entry.action instanceof EntityAIMaidEdible) {
                require(found == null, "exactly one registered edible goal");
                found = (EntityAIMaidEdible) entry.action;
            }
        }
        return found;
    }

    private void startAction() {
        require(maid.hasHome(), "maid has a native home restriction");
        require(
            maid.getHomePosition().posX == INITIAL_HOME_X && maid.getHomePosition().posY == Y
                && maid.getHomePosition().posZ == Z,
            "active WORK restriction is centered at the configured home point");
        require(maid.onGround, "maid settles on the stone floor");
        require(
            maid.getBrain()
                .getActivity() == MaidActivity.RIDE_WORK,
            "maid prepares in seated WORK");
        maid.getBrain()
            .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
        maid.setSitting(false);
        actionStarted = true;
        record("ACTION_START homeCenter=" + INITIAL_HOME_X + " maidBlock=" + MAID_X + " actualEntity=true");
    }

    private void exerciseSearchCenters() {
        String caseName = System.getProperty("tlm.edible.search.center.case", "fixed");
        if ("range".equals(caseName)) {
            exerciseSearchRange();
            return;
        }
        if ("order".equals(caseName)) {
            exerciseSearchOrder();
            return;
        }
        if ("owner".equals(caseName)) {
            exerciseOwnerDistance();
            return;
        }
        require(
            maid.getBrain()
                .getActivity() == MaidActivity.WORK,
            "unseated maid enters WORK before searching");
        require(maid.isWithinHomeDistance(INITIAL_HOME_X + 4, Y, Z), "initial edible is inside home restriction");
        require(Math.abs((INITIAL_HOME_X + 4) - MAID_X) > 5, "initial edible is outside the maid-centered scan");

        setExpectedTarget(INITIAL_HOME_X + 4);
        require(goal.shouldExecute(), "first search uses restriction center instead of maid position");
        require(edible.matched, "home-centered candidate reaches the production edible predicate");
        goal.startExecuting();
        requireNativeRoute(INITIAL_HOME_X + 4, "first home-centered target");
        record("HOME_CENTER PASS center=" + INITIAL_HOME_X + " target=" + (INITIAL_HOME_X + 4));
        goal.resetTask();

        require(world.setBlockToAir(INITIAL_HOME_X + 4, Y, Z), "remove the first edible target");
        require(world.setBlock(INITIAL_HOME_X + 8, Y, Z, Blocks.melon_block), "place cached-center edible");
        tickSearchCooldown();
        setExpectedTarget(INITIAL_HOME_X + 8);
        require(
            Math.abs((INITIAL_HOME_X + 8) - INITIAL_HOME_X) > 5,
            "cached-center candidate is outside the restriction-center scan");
        require(
            Math.abs((INITIAL_HOME_X + 8) - MAID_X) > 5,
            "cached-center candidate is outside the maid-centered scan");
        require(goal.shouldExecute(), "next search reuses the previous target inside home restriction");
        require(edible.matched, "cached-center candidate reaches the production edible predicate");
        goal.startExecuting();
        requireNativeRoute(INITIAL_HOME_X + 8, "cached work-position target");
        record("CACHED_WORK_POSITION PASS previous=" + (INITIAL_HOME_X + 4) + " target=" + (INITIAL_HOME_X + 8));
        goal.resetTask();

        require(world.setBlockToAir(INITIAL_HOME_X + 8, Y, Z), "remove the cached-center edible");

        changeScheduledActivity(14000L, "idle", IDLE_HOME_X, MaidActivity.IDLE);
        require(maid.isWithinHomeDistance(INITIAL_HOME_X + 8, Y, Z), "work cache remains inside idle restriction");
        require(world.setBlock(IDLE_TARGET_X, Y, Z, Blocks.melon_block), "place idle-centered edible");
        setExpectedTarget(IDLE_TARGET_X);
        require(
            Math.abs(IDLE_TARGET_X - (INITIAL_HOME_X + 8)) > 5,
            "idle candidate is outside the previous work-position scan");
        require(goal.shouldExecute(), "IDLE starts at its restriction center instead of the WORK cache");
        require(edible.matched, "idle-centered candidate reaches the production edible predicate");
        goal.startExecuting();
        requireNativeRoute(IDLE_TARGET_X, "idle-centered target");
        record("IDLE_WORK_CACHE_ISOLATION PASS previousWork=" + (INITIAL_HOME_X + 8) + " target=" + IDLE_TARGET_X);
        goal.resetTask();

        require(world.setBlockToAir(IDLE_TARGET_X, Y, Z), "remove the idle-centered edible");
        changeScheduledActivity(1000L, "work", INITIAL_HOME_X, MaidActivity.WORK);
        require(maid.isWithinHomeDistance(IDLE_TARGET_X, Y, Z), "idle cache remains inside work restriction");
        require(
            Math.abs(WORK_AFTER_IDLE_TARGET_X - INITIAL_HOME_X) > 5,
            "work candidate is outside the restriction-center scan");
        require(
            Math.abs(WORK_AFTER_IDLE_TARGET_X - IDLE_TARGET_X) > 5,
            "work candidate is outside the previous idle-position scan");
        require(
            Math.abs(WORK_AFTER_IDLE_TARGET_X - (INITIAL_HOME_X + 8)) <= 5,
            "work candidate remains near the cached work position");
        require(
            world.setBlock(WORK_AFTER_IDLE_TARGET_X, Y, Z, Blocks.melon_block),
            "place work candidate near its independent cached position");
        tickSearchCooldown();
        setExpectedTarget(WORK_AFTER_IDLE_TARGET_X);
        require(goal.shouldExecute(), "WORK resumes its own cached position after IDLE");
        require(edible.matched, "work candidate reaches the production edible predicate");
        goal.startExecuting();
        requireNativeRoute(WORK_AFTER_IDLE_TARGET_X, "work target after IDLE");
        record(
            "WORK_IDLE_CACHE_ISOLATION PASS previousIdle=" + IDLE_TARGET_X
                + " workCache="
                + (INITIAL_HOME_X + 8)
                + " target="
                + WORK_AFTER_IDLE_TARGET_X);
        goal.resetTask();

        require(world.setBlockToAir(WORK_AFTER_IDLE_TARGET_X, Y, Z), "remove the work candidate after activity switch");
        int nextHomeX = MOVED_HOME_X;
        maid.setSchedulePoint("work", nextHomeX, Y, Z);
        maid.setSchedulePoint("rest", nextHomeX, Y, Z);
        maid.setPosition(nextHomeX + 0.75D, Y, Z + 0.5D);
        maid.updateHomeRestriction();
        require(maid.getHomePosition().posX == nextHomeX, "home restriction follows the new schedule center");
        require(
            !maid.isWithinHomeDistance(WORK_AFTER_IDLE_TARGET_X, Y, Z),
            "previous work position is outside the updated restriction");
        require(world.setBlock(nextHomeX + 2, Y, Z, Blocks.melon_block), "place updated-home edible");
        tickSearchCooldown();
        setExpectedTarget(nextHomeX + 2);
        require(goal.shouldExecute(), "out-of-restriction work position falls back to the new restriction center");
        require(edible.matched, "updated-home candidate reaches the production edible predicate");
        goal.startExecuting();
        require(
            maid.getNavigator()
                .noPath(),
            "updated-home target is in direct interaction range");
        record("UPDATED_HOME_CENTER PASS expiredPrevious=" + WORK_AFTER_IDLE_TARGET_X + " center=" + nextHomeX);
        goal.resetTask();

        require(world.setBlockToAir(nextHomeX + 2, Y, Z), "remove the updated-home edible");
        maid.setHomeMode(false);
        maid.setPosition(MAID_X + 0.75D, Y, Z + 0.5D);
        attachOwner();
        require(!maid.hasHome(), "turning home mode off removes the active restriction");
        require(world.setBlock(MAID_X + 1, Y, Z, Blocks.melon_block), "place entity-centered edible");
        tickSearchCooldown();
        setExpectedTarget(MAID_X + 1);
        require(goal.shouldExecute(), "without restriction the search falls back to the maid block position");
        require(edible.matched, "entity-centered candidate reaches the production edible predicate");
        goal.startExecuting();
        require(
            maid.getNavigator()
                .noPath(),
            "entity-centered target is in direct interaction range");
        record("ENTITY_BLOCK_CENTER PASS maidBlock=" + MAID_X + " target=" + (MAID_X + 1));
        record("WORLD_PASS nativeWorld=true productionGoal=true centerCases=6");
        finish(null);
    }

    private void exerciseSearchOrder() {
        require(
            maid.getBrain()
                .getActivity() == MaidActivity.WORK,
            "order probe runs in production WORK activity");
        maid.setPosition(INITIAL_HOME_X + 0.75D, Y, Z + 0.5D);
        require(
            maid.getHomePosition().posX == INITIAL_HOME_X && maid.getHomePosition().posY == Y,
            "fresh edible goal searches from its uncached home center");

        int upperCenterX = INITIAL_HOME_X;
        int upperCenterY = Y + 1;
        int firstRingX = INITIAL_HOME_X + 1;
        int firstRingY = Y - 1;
        require(world.setBlock(upperCenterX, upperCenterY, Z, Blocks.melon_block), "place upper-center edible");
        require(world.setBlock(firstRingX, firstRingY, Z, Blocks.melon_block), "place lower first-ring edible");
        edible.setExpectedTargets(firstRingX, firstRingY, upperCenterX, upperCenterY);

        require(goal.shouldExecute(), "production goal selects one of the competing reachable edibles");
        require(edible.matched, "competing edible reaches the production predicate");
        require(
            edible.matchedX == firstRingX && edible.matchedY == firstRingY,
            "vertical-first ring order selects the lower first-ring edible");
        goal.startExecuting();
        require(
            maid.getNavigator()
                .noPath(),
            "both order candidates are in direct interaction range");
        goal.updateTask();
        require(
            edible.consumed && edible.consumedX == firstRingX && edible.consumedY == firstRingY,
            "use task consumes the same edible chosen by the upstream scan order");
        record(
            "VERTICAL_FIRST_RING_ORDER PASS first=" + firstRingX
                + ","
                + firstRingY
                + " second="
                + upperCenterX
                + ","
                + upperCenterY);
        require(world.setBlockToAir(upperCenterX, upperCenterY, Z), "remove upper-center edible after order probe");
        require(world.setBlock(firstRingX, firstRingY, Z, Blocks.stone), "restore first-ring floor after order probe");

        exerciseSameLayerOrder(firstRingX, INITIAL_HOME_X, "CENTER_BEFORE_RING");
        exerciseSameLayerOrder(firstRingX + 1, firstRingX - 1, "POSITIVE_X_BEFORE_NEGATIVE_X");
        record("WORLD_PASS nativeWorld=true productionGoal=true orderCases=3");
        finish(null);
    }

    private void attachOwner() {
        if (owner == null) {
            owner = new FakePlayer(world, new GameProfile(new UUID(0L, 244L), "EdibleOwner"));
        }
        owner.setPosition(MAID_X + 0.5D, Y, Z + 0.5D);
        if (!world.playerEntities.contains(owner)) world.playerEntities.add(owner);
        maid.setMaidOwner(owner);
        require(maid.getOwner() == owner, "native UUID lookup resolves the temporary owner");
    }

    private void exerciseOwnerDistance() {
        require(
            maid.getBrain()
                .getActivity() == MaidActivity.WORK,
            "owner probes run in production WORK activity");
        maid.setHomeMode(false);
        maid.setPosition(MAID_X + 0.75D, Y, Z + 0.5D);
        int targetX = MAID_X + 1;
        require(world.setBlock(targetX, Y, Z, Blocks.melon_block), "place directly reachable owner-distance target");
        attachOwner();
        world.playerEntities.remove(owner);
        require(maid.getOwner() == null, "owner UUID remains set but its player is absent");
        exerciseOwnerProbe("NON_HOME_MISSING_OWNER", false);

        attachOwner();
        owner.setPosition(targetX + 8.5D, Y + 0.5D, Z + 0.5D);
        require(
            owner.getDistanceSq(targetX + 0.5D, Y + 0.5D, Z + 0.5D) == 64.0D,
            "owner is exactly eight blocks from target center");
        exerciseOwnerProbe("OWNER_EXACTLY_EIGHT", false);

        owner.setPosition(targetX + 8.25D, Y + 0.5D, Z + 0.5D);
        require(
            owner.getDistanceSq(targetX + 0.5D, Y + 0.5D, Z + 0.5D) == 60.0625D,
            "owner is inside center radius but outside block-corner radius");
        exerciseOwnerProbe("OWNER_INSIDE_EIGHT", true);

        owner.setPosition(targetX + 8.75D, Y + 0.5D, Z + 0.5D);
        exerciseOwnerProbe("OWNER_OUTSIDE_EIGHT", false);

        owner.setPosition(targetX + 7.5D, Y + 4.5D, Z + 0.5D);
        require(
            owner.getDistanceSq(targetX + 0.5D, Y + 0.5D, Z + 0.5D) == 65.0D,
            "three-dimensional distance exceeds eight with horizontal distance seven");
        exerciseOwnerProbe("OWNER_VERTICAL_DISTANCE", false);

        maid.setSchedulePoint("work", MAID_X, Y, Z);
        maid.setHomeMode(true);
        require(maid.isHomeMode() && maid.hasHome(), "home bypass has an active native restriction");
        owner.setPosition(targetX + 100.5D, Y + 0.5D, Z + 0.5D);
        exerciseOwnerProbe("HOME_DISTANT_OWNER", true);
        world.playerEntities.remove(owner);
        require(maid.getOwner() == null, "home bypass also sees the owner as absent");
        exerciseOwnerProbe("HOME_MISSING_OWNER", true);
        record("WORLD_PASS nativeWorld=true productionGoal=true ownerCases=7");
        finish(null);
    }

    private void exerciseOwnerProbe(String label, boolean expectedSelection) {
        tickSearchCooldownFully();
        setExpectedTarget(MAID_X + 1);
        require(goal.shouldExecute() == expectedSelection, label + " has the expected target selection");
        require(edible.matched, label + " reaches the edible predicate before owner filtering");
        if (expectedSelection) {
            goal.startExecuting();
            require(
                maid.getNavigator()
                    .noPath(),
                label + " target is directly reachable");
            require(goal.continueExecuting(), label + " retains its selected target");
            goal.resetTask();
        }
        record(label + " PASS selected=" + expectedSelection + " resolvedOwner=" + (maid.getOwner() != null));
    }

    private void exerciseSameLayerOrder(int expectedX, int alternativeX, String label) {
        tickSearchCooldownFully();
        require(world.setBlock(expectedX, Y - 1, Z, Blocks.melon_block), "place expected same-layer edible");
        require(world.setBlock(alternativeX, Y - 1, Z, Blocks.melon_block), "place alternative same-layer edible");
        edible.setExpectedTargets(expectedX, Y - 1, alternativeX, Y - 1);
        require(goal.shouldExecute(), label + " finds a competing same-layer target");
        require(edible.matched && edible.matchedX == expectedX, label + " selects the upstream candidate");
        goal.startExecuting();
        require(
            maid.getNavigator()
                .noPath(),
            label + " candidates remain in direct interaction reach");
        goal.updateTask();
        require(edible.consumed && edible.consumedX == expectedX, label + " consumes the selected target");
        record(label + " PASS first=" + expectedX + " second=" + alternativeX + " targetY=" + (Y - 1));
        require(world.setBlock(expectedX, Y - 1, Z, Blocks.stone), "restore expected candidate floor");
        require(world.setBlock(alternativeX, Y - 1, Z, Blocks.stone), "restore alternative candidate floor");
    }

    private void exerciseSearchRange() {
        require(
            maid.getBrain()
                .getActivity() == MaidActivity.WORK,
            "range probes run in production WORK activity");

        GeneralConfig.maidWorkRange = 3;
        maid.updateHomeRestriction();
        require(maid.func_110174_bM() == 3.0F, "native home radius updates to the configured work range");
        require(world.setBlock(62, Y, Z, Blocks.melon_block), "place in-range cache seed");
        setExpectedTarget(62);
        require(!goal.shouldExecute(), "maid outside the small home cylinder cannot reach its edible targets");
        require(edible.matched, "outside-home rejection follows the edible predicate");
        record("OUTSIDE_HOME_BFS_BOUNDARY PASS maidBlock=" + MAID_X + " center=" + INITIAL_HOME_X + " range=3");
        tickSearchCooldownFully();
        maid.setPosition(INITIAL_HOME_X - 0.5D, Y, Z + 0.5D);
        require(maid.isWithinHomeDistanceCurrentPosition(), "range probes start inside the native home restriction");
        setExpectedTarget(62);
        require(goal.shouldExecute(), "small home range includes the second block from its center");
        require(edible.matched, "small home range invokes the edible predicate for its cache seed");
        goal.startExecuting();
        requireNativeRoute(62, "small-radius cache seed");
        record("SMALL_HOME_CACHE_SEED PASS center=" + INITIAL_HOME_X + " target=62 range=3");
        goal.resetTask();
        require(world.setBlockToAir(62, Y, Z), "remove the small-radius cache seed");

        require(
            maid.isWithinHomeDistance(64, Y, Z) == false,
            "next candidate lies outside the radius-three home restriction");
        require(Math.abs(64 - 62) <= 2, "outside candidate remains within the cached scan window");
        tickSearchCooldown();
        setExpectedTarget(64);
        require(!goal.shouldExecute(), "restriction rejects an outside cached candidate");
        require(!edible.matched, "restriction filters the candidate before the edible predicate");
        record("HOME_RESTRICTION_PREFILTER PASS candidate=64 cache=62");
        tickSearchCooldownFully();

        require(world.setBlock(62, Y, Z, Blocks.melon_block), "restore a valid work-cache seed");
        setExpectedTarget(62);
        require(goal.shouldExecute(), "work search succeeds again from its restriction center");
        require(edible.matched, "restored cache seed reaches the edible predicate");
        goal.startExecuting();
        goal.resetTask();
        require(world.setBlockToAir(62, Y, Z), "remove the restored work-cache seed");
        require(maid.isWithinHomeDistance(58, Y, Z), "opposite-side candidate remains within home restriction");
        require(Math.abs(58 - 62) > 2, "opposite-side candidate is beyond the radius-three cached window");
        tickSearchCooldown();
        setExpectedTarget(58);
        require(!goal.shouldExecute(), "small home radius limits the cached-position scan");
        require(!edible.matched, "small-radius boundary candidate is never inspected");
        record("SMALL_HOME_CACHED_WINDOW PASS cache=62 candidate=58 range=3");
        tickSearchCooldownFully();

        maid.setHomeMode(false);
        maid.setPosition(MAID_X + 0.75D, Y, Z + 0.5D);
        attachOwner();
        GeneralConfig.maidNonHomeRange = 8;
        require(!maid.hasHome(), "non-home probe removes the home restriction");
        require(world.setBlock(58, Y, Z, Blocks.melon_block), "place non-home cap-edge edible");
        require(Math.abs(58 - MAID_X) == 5, "cap-edge edible is five blocks from the maid block position");
        setExpectedTarget(58);
        require(!goal.shouldExecute(), "non-home range eight is capped to five search rings");
        require(!edible.matched, "offset-five non-home candidate is never inspected");
        record("NON_HOME_CAP_EDGE PASS center=" + MAID_X + " target=58 configuredRange=8");
        tickSearchCooldownFully();

        require(world.setBlockToAir(58, Y, Z), "remove non-home cap-edge edible");
        require(world.setBlock(57, Y, Z, Blocks.melon_block), "place non-home in-range edible");
        setExpectedTarget(57);
        require(goal.shouldExecute(), "non-home cap includes the fourth-block offset");
        require(edible.matched, "offset-four non-home candidate reaches the edible predicate");
        goal.startExecuting();
        requireNativeRoute(57, "non-home in-range target");
        record("NON_HOME_INSIDE_CAP PASS center=" + MAID_X + " target=57 configuredRange=8");
        goal.resetTask();
        require(world.setBlockToAir(57, Y, Z), "remove non-home in-range edible");

        GeneralConfig.maidWorkRange = 12;
        maid.setSchedulePoint("work", MAID_X, Y, Z);
        maid.setHomeMode(true);
        require(
            maid.getHomePosition().posX == MAID_X && maid.getHomePosition().posY == Y,
            "vertical probes use a home-centered search at the maid's current height");
        require(world.setBlock(MAID_X, Y + 2, Z, Blocks.melon_block), "place above-range vertical edible");
        setExpectedTarget(MAID_X, Y + 2);
        require(!goal.shouldExecute(), "vertical search excludes two blocks above its center");
        require(!edible.matched, "above-range candidate never reaches the edible predicate");
        record("VERTICAL_ABOVE_BOUNDARY PASS centerY=" + Y + " targetY=" + (Y + 2));
        require(world.setBlockToAir(MAID_X, Y + 2, Z), "remove above-range vertical edible");
        tickSearchCooldownFully();

        require(world.setBlock(MAID_X, Y + 1, Z, Blocks.melon_block), "place upper in-range vertical edible");
        setExpectedTarget(MAID_X, Y + 1);
        require(goal.shouldExecute(), "vertical search includes one block above its center");
        require(edible.matched, "upper in-range candidate reaches the edible predicate");
        goal.startExecuting();
        require(
            maid.getNavigator()
                .noPath(),
            "upper in-range target stays within interaction reach");
        record("VERTICAL_UPPER_EDGE PASS centerY=" + Y + " targetY=" + (Y + 1));
        goal.resetTask();
        require(world.setBlockToAir(MAID_X, Y + 1, Z), "remove upper in-range vertical edible");
        tickSearchCooldownFully();

        maid.setSchedulePoint("work", MAID_X, Y + 3, Z);
        maid.updateHomeRestriction();
        require(
            maid.getHomePosition().posX == MAID_X && maid.getHomePosition().posY == Y + 3,
            "lower-boundary probe moves the home restriction three blocks above the maid");
        require(world.setBlock(MAID_X, Y - 2, Z, Blocks.melon_block), "place lower in-range vertical edible");
        setExpectedTarget(MAID_X, Y - 2);
        require(goal.shouldExecute(), "vertical search includes three blocks below its center");
        require(edible.matched, "lower in-range candidate reaches the edible predicate");
        goal.startExecuting();
        require(
            maid.getNavigator()
                .noPath(),
            "lower in-range target stays within interaction reach");
        record("VERTICAL_LOWER_EDGE PASS cachedCenterY=" + (Y + 1) + " targetY=" + (Y - 2));
        goal.resetTask();
        require(world.setBlockToAir(MAID_X, Y - 2, Z), "remove lower in-range vertical edible");
        tickSearchCooldownFully();

        require(world.setBlock(MAID_X, Y - 6, Z, Blocks.melon_block), "place below-range vertical edible");
        setExpectedTarget(MAID_X, Y - 6);
        require(!goal.shouldExecute(), "vertical search excludes four blocks below its center");
        require(!edible.matched, "below-range candidate never reaches the edible predicate");
        record("VERTICAL_BELOW_BOUNDARY PASS cachedCenterY=" + (Y - 2) + " targetY=" + (Y - 6));
        require(world.setBlockToAir(MAID_X, Y - 6, Z), "remove below-range vertical edible");
        record("WORLD_PASS nativeWorld=true productionGoal=true rangeCases=10");
        finish(null);
    }

    private void setExpectedTarget(int x) {
        setExpectedTarget(x, Y);
    }

    private void setExpectedTarget(int x, int y) {
        edible.expectedX = x;
        edible.expectedY = y;
        edible.matched = false;
    }

    private void changeScheduledActivity(long worldTime, String point, int centerX, MaidActivity expectedActivity) {
        world.setWorldTime(worldTime);
        maid.setSchedulePoint(point, centerX, Y, Z);
        maid.updateHomeRestriction();
        maid.getBrain()
            .tick();
        require(
            maid.getBrain()
                .getActivity() == expectedActivity,
            "schedule transitions the production brain to " + expectedActivity);
        require(
            maid.getHomePosition().posX == centerX,
            "active " + expectedActivity + " restriction uses its own schedule point");
        maid.setPosition(centerX + 0.75D, Y, Z + 0.5D);
    }

    private void requireNativeRoute(int targetX, String label) {
        require(
            !maid.getNavigator()
                .noPath(),
            label + " starts native navigation");
        PathEntity route = maid.getNavigator()
            .getPath();
        require(route != null && route.getFinalPathPoint() != null, label + " has a final path point");
        PathPoint end = route.getFinalPathPoint();
        require(
            Math.abs(end.xCoord - targetX) <= 1 && Math.abs(end.yCoord - Y) <= 1 && Math.abs(end.zCoord - Z) <= 1,
            label + " routes to the selected edible block");
    }

    private void tickSearchCooldown() {
        for (int tick = 0; tick <= CHECK_INTERVAL; tick++) goal.tickSearchCooldown();
    }

    private void tickSearchCooldownFully() {
        for (int tick = 0; tick <= CHECK_INTERVAL * 2; tick++) goal.tickSearchCooldown();
    }

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_EDIBLE_SEARCH_CENTER " + line);
    }

    private void finish(Throwable failure) {
        if (done) return;
        done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL tick=" + scenarioTicks + " " + failure);
        }
        try {
            if (owner != null) world.playerEntities.remove(owner);
            if (maid != null) maid.setDead();
            for (ForgeChunkManager.Ticket ticket : chunkTickets) ForgeChunkManager.releaseTicket(ticket);
            if (failure == null) {
                String caseName = System.getProperty("tlm.edible.search.center.case", "fixed");
                if ("range".equals(caseName)) {
                    record("PASS actualWorld=true productionGoal=true rangeCases=10");
                } else if ("order".equals(caseName)) {
                    record("PASS actualWorld=true productionGoal=true orderCases=3");
                } else if ("owner".equals(caseName)) {
                    record("PASS actualWorld=true productionGoal=true ownerCases=7");
                } else {
                    record("PASS actualWorld=true productionGoal=true centerCases=6");
                }
            }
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
            if (maid.getBrain()
                .getActivity() == MaidActivity.WORK) {
                exerciseSearchCenters();
                return;
            }
            require(scenarioTicks < TIMEOUT_TICKS, "maid enters WORK before search-center probe timeout");
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private final class SearchEdible implements IMaidEdibleBlock {

        private int expectedX;
        private int expectedY;
        private int alternativeX;
        private int alternativeY;
        private int matchedX;
        private int matchedY;
        private int consumedX;
        private int consumedY;
        private boolean orderProbe;
        private boolean matched;
        private boolean consumed;

        private void setExpectedTargets(int expectedX, int expectedY, int alternativeX, int alternativeY) {
            this.expectedX = expectedX;
            this.expectedY = expectedY;
            this.alternativeX = alternativeX;
            this.alternativeY = alternativeY;
            this.orderProbe = true;
            this.matched = false;
            this.consumed = false;
        }

        @Override
        public boolean shouldMoveTo(EntityMaid candidate, int x, int y, int z, Block block, int metadata) {
            boolean expectedCandidate = x == expectedX && y == expectedY;
            boolean alternativeCandidate = this.orderProbe && x == this.alternativeX && y == this.alternativeY;
            if (candidate == maid && (expectedCandidate || alternativeCandidate)
                && z == Z
                && block == Blocks.melon_block) {
                matched = true;
                matchedX = x;
                matchedY = y;
                return true;
            }
            return false;
        }

        @Override
        public int getFavorabilityPoints(EntityMaid candidate, int x, int y, int z, Block block, int metadata) {
            return 1;
        }

        @Override
        public boolean consume(EntityMaid candidate, int x, int y, int z, Block block, int metadata) {
            if (candidate == maid && this.orderProbe) {
                this.consumed = true;
                this.consumedX = x;
                this.consumedY = y;
                return true;
            }
            throw new AssertionError("search-center probe must select a target without consuming it");
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
