package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAmbient;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidEdible;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real world-scheduled edible work; callbacks observe outcomes without driving the production goal. */
@Mod(
    modid = "tlm_edible_lifecycle_smoke",
    name = "Maid edible lifecycle smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidEdibleLifecycleSmoke {

    private static final int START_TICK = 40;
    private static final int SETTLE_TICKS = 25;
    private static final int TIMEOUT_TICKS = 4300;
    private static final int FOOD_SLOT = MaidInventory.EQUIPMENT_SLOTS;
    private static final int Y = 80;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> violations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> chunkTickets = new ArrayList<ForgeChunkManager.Ticket>();
    private final List<Probe> probes = new ArrayList<Probe>();
    private WorldServer world;
    private Probe alternating;
    private Probe cake;
    private Probe rejectedConsume;
    private Probe rejectedPlace;
    private int serverTicks;
    private int scenarioTicks;
    private long startWorldTick;
    private long resumeWorldTick = -1;
    private boolean started;
    private boolean actionStarted;
    private boolean done;
    private boolean sawNativePath;
    private boolean pauseStarted;
    private boolean pauseFinished;
    private boolean phaseSwitched;
    private long phaseSwitchTick;
    private long cakeFailedRetry = -1;
    private long placeFalseFailedRetry = -1;
    private long consumeFalseFailedRetry = -1;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MaidEdibleBlockManager.register(new CallbackEdible());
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
        world.getGameRules()
            .setOrCreateGameRule("mobGriefing", "true");
        world.setWorldTime(1000L);
        // Full search boxes, including Hodgepodge's range+16 entity-path margin.
        // 56 chunks use three tickets, never exceeding 24 chunks per ticket.
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        for (int x = -1; x <= 6; x++) {
            for (int z = -1; z <= 5; z++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate force-loading ticket");
                    chunkTickets.add(ticket);
                    held = 0;
                }
                world.theChunkProviderServer.loadChunk(x, z);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(x, z));
                held++;
            }
        }
        alternating = createProbe("ALTERNATING", 30, 24, 33, 31);
        cake = createProbe("CAKE", 64, 24, 65, 65);
        rejectedConsume = createProbe("CONSUME_FALSE", 30, 48, 31, 31);
        rejectedPlace = createProbe("PLACE_FALSE", 64, 48, 65, 65);
        world.setBlock(alternating.foodX, Y, alternating.z, Blocks.melon_block);
        world.setBlock(rejectedConsume.foodX, Y, rejectedConsume.z, Blocks.melon_block);
        world.setBlock(cake.placeX, Y - 1, cake.z, ModBlocks.SNACK_CABINET);
        alternating.maid.getMaidInventory()
            .setInventorySlotContents(FOOD_SLOT, new ItemStack(Items.stick, 2));
        cake.maid.getMaidInventory()
            .setInventorySlotContents(FOOD_SLOT, new ItemStack(Items.cake));
        rejectedConsume.maid.getMaidInventory()
            .setInventorySlotContents(FOOD_SLOT, new ItemStack(Items.stick, 2));
        rejectedPlace.maid.getMaidInventory()
            .setInventorySlotContents(FOOD_SLOT, new ItemStack(Items.stick, 2));
        started = true;
        record(
            "START seed=" + Long.getLong("tlm.edible.lifecycle.seed", 0L)
                + " case="
                + System.getProperty("tlm.edible.lifecycle.case", "fixed")
                + " probes=4");
    }

    private Probe createProbe(String name, int x, int z, int foodX, int placeX) {
        for (int blockX = x - 6; blockX <= x + 6; blockX++) {
            for (int blockZ = z - 6; blockZ <= z + 6; blockZ++) {
                world.setBlock(blockX, Y - 1, blockZ, Blocks.stone);
                for (int y = Y; y <= Y + 6; y++) world.setBlock(blockX, y, blockZ, Blocks.air);
            }
        }
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x + 0.5D, Y, z + 0.5D);
        maid.setTamed(true);
        maid.setFavorability(64);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setHomeMode(true);
        maid.setPickupEnabled(false);
        maid.setSitting(true);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.edible.lifecycle.seed", 0L) + probes.size());
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            if (entry.action instanceof EntityAIMaidAmbient) maid.tasks.removeTask(entry.action);
        }
        require(maid.setTask(TaskIdle.ID), "select quiet registered task");
        maid.forceSpawn = true;
        require(world.spawnEntityInWorld(maid), "spawn real tamed home-mode maid");
        Probe probe = new Probe(name, maid, x, z, foodX, placeX);
        probes.add(probe);
        return probe;
    }

    private void startAction() {
        for (Probe probe : probes) {
            require(probe.maid.onGround, probe.name + " settles on native stone-floor collision");
            require(probe.maid.isTamed() && probe.maid.isHomeMode(), probe.name + " is tamed and in home mode");
            checkSearchChunks(probe);
            probe.goal = findRegisteredGoal(probe.maid);
            require(probe.goal != null, probe.name + " retains the production edible goal");
            require(
                probe.maid.getBrain()
                    .getActivity() == MaidActivity.RIDE_WORK,
                probe.name + " prepares in seated WORK");
            probe.initialEntityTick = probe.maid.ticksExisted;
            probe.initialFavorability = probe.maid.getFavorability();
        }
        require(
            alternating.maid.getDistanceSq(alternating.foodX + 0.5D, Y + 0.5D, alternating.z + 0.5D) > 2.25D,
            "first custom consumption requires actual navigation");
        PathEntity path = alternating.maid.getNavigator()
            .getPathToXYZ(alternating.foodX + 0.5D, Y, alternating.z + 0.5D);
        require(path != null && path.getFinalPathPoint() != null, "custom food has a native navigation route");
        require(
            world.getBlock(cake.placeX, Y - 1, cake.z) == ModBlocks.SNACK_CABINET
                && world.isAirBlock(cake.placeX, Y, cake.z),
            "cake begins over an empty snack stand");
        startWorldTick = world.getTotalWorldTime();
        actionStarted = true;
        scenarioTicks = 0;
        for (Probe probe : probes) probe.maid.setSitting(false);
        record("ACTION_START actualWorld=" + startWorldTick + " registeredGoal=true nativeNavigation=true");
    }

    private static EntityAIMaidEdible findRegisteredGoal(EntityMaid maid) {
        EntityAIMaidEdible found = null;
        for (EntityAITasks.EntityAITaskEntry entry : maid.tasks.taskEntries) {
            if (entry.action instanceof EntityAIMaidEdible) {
                require(found == null, "exactly one registered edible goal per maid");
                found = (EntityAIMaidEdible) entry.action;
            }
        }
        return found;
    }

    private void checkSearchChunks(Probe probe) {
        int x = MathHelper.floor_double(probe.maid.posX);
        int y = MathHelper.floor_double(probe.maid.posY + 1.0D);
        int z = MathHelper.floor_double(probe.maid.posZ);
        int margin = (int) (probe.maid.getNavigator()
            .getPathSearchRange() + 16.0F);
        require(
            world.checkChunksExist(x - margin, y - margin, z - margin, x + margin, y + margin, z + margin),
            probe.name + " full native path search box remains loaded");
    }

    private long elapsed() {
        return world.getTotalWorldTime() - startWorldTick;
    }

    private void observeSearch(Probe probe, String action) {
        if (!actionStarted || probe.complete) return;
        long tick = elapsed();
        if (probe.lastSearchTick == tick && action.equals(probe.lastSearchAction)) return;
        if (probe.lastSearchTick == tick && !action.equals(probe.lastSearchAction)) {
            behavior(false, probe.name + " cannot fall back to another action in the same search");
        }
        probe.lastSearchTick = tick;
        probe.lastSearchAction = action;
        probe.searchActions.add(action);
        probe.searchTicks.add(tick);
        record(probe.name + " SEARCH action=" + action + " tick=" + tick);
    }

    private void callback(Probe probe, String action, int x, int z, boolean result) {
        long tick = elapsed();
        probe.actions.add(action);
        probe.actionTicks.add(tick);
        probe.lastCallbackTick = tick;
        record(
            probe.name + " CALLBACK action="
                + action
                + " tick="
                + tick
                + " x="
                + x
                + " z="
                + z
                + " result="
                + result
                + " favorabilityBefore="
                + probe.maid.getFavorability()
                + " rewardReadyBefore="
                + probe.maid.canTakeEdibleBlock());
        if (probe == alternating) {
            int index = probe.actions.size() - 1;
            String expected = index % 2 == 1 ? "PLACE" : "STEAL";
            behavior(index < 4 && expected.equals(action), "ALTERNATING expected STEAL,PLACE,STEAL then IDLE PLACE");
            if (index == 0) behavior(
                x == probe.foodX && sawNativePath,
                "ALTERNATING first steals existing remote food using native navigation");
        }
    }

    private void checkWorldProgress() {
        for (Probe probe : probes) {
            require(probe.maid.isEntityAlive(), probe.name + " stays alive");
            checkSearchChunks(probe);
            if (!probe.complete) {
                MaidActivity expected = probe == alternating && phaseSwitched ? MaidActivity.IDLE
                    : probe.maid.isSitting() ? MaidActivity.RIDE_WORK : MaidActivity.WORK;
                require(
                    probe.maid.getBrain()
                        .getActivity() == expected,
                    probe.name + " stays in the intended schedule");
            }
            if (probe.lastCallbackTick == elapsed()) {
                behavior(!probe.goal.continueExecuting(), probe.name + " matched callback ends the current target");
                behavior(
                    probe.maid.getNavigator()
                        .noPath(),
                    probe.name + " matched callback clears native navigation");
            }
        }
        if (!sawNativePath && alternating.actions.isEmpty()
            && !alternating.maid.getNavigator()
                .noPath()) {
            sawNativePath = true;
            record("ALTERNATING NATIVE_PATH tick=" + elapsed());
        }
        checkAlternating();
        checkCake();
        checkConsumeFalse();
        checkPlaceFalse();
        if (!violations.isEmpty() && elapsed() >= 20) {
            throw new AssertionError("behavior violations=" + violations);
        }
        boolean allComplete = true;
        for (Probe probe : probes) allComplete &= probe.complete;
        if (allComplete) {
            require(
                cakeFailedRetry >= 0 && placeFalseFailedRetry >= 0 && consumeFalseFailedRetry >= 0,
                "all three failed-search retry intervals were observed");
            record(
                "FAILED_RETRY_INTERVALS cake=" + cakeFailedRetry
                    + " placeFalse="
                    + placeFalseFailedRetry
                    + " consumeFalse="
                    + consumeFalseFailedRetry);
            require(
                cakeFailedRetry > 920 || placeFalseFailedRetry > 920 || consumeFalseFailedRetry > 920,
                "seeded failed-search retries do not all collapse to the fixed 900-tick success cooldown");
            require(
                world.getTotalWorldTime() - startWorldTick == scenarioTicks,
                "actual world ticks match the scenario");
            for (Probe probe : probes) {
                require(
                    probe.maid.ticksExisted - probe.initialEntityTick == scenarioTicks,
                    probe.name + " real entity ticks advance exactly once per world tick");
            }
            record(
                "WORLD_PASS worldTickDelta=" + elapsed()
                    + " entityTicks=true nativeNavigation="
                    + sawNativePath
                    + " customCallbacks=true probes=4");
            finish(null);
            return;
        }
        require(scenarioTicks < TIMEOUT_TICKS, "all edible lifecycle scenarios complete; summary=" + summary());
    }

    private void checkAlternating() {
        Probe probe = alternating;
        if (probe.complete || probe.actions.isEmpty()) return;
        if (!pauseStarted && "STEAL".equals(probe.actions.get(0))) {
            behavior(
                probe.maid.getFavorability() == probe.initialFavorability + 2,
                "ALTERNATING first successful consume grants exactly two favorability");
            behavior(!probe.maid.canTakeEdibleBlock(), "ALTERNATING consume starts only the reward cooldown");
            behavior(
                probe.maid.getDistanceSq(probe.x + 0.5D, Y, probe.z + 0.5D) > 0.25D,
                "ALTERNATING maid really moves to the food");
            probe.maid.setSitting(true);
            pauseStarted = true;
            resumeWorldTick = world.getTotalWorldTime() + 60;
            record("ALTERNATING PAUSE tick=" + elapsed() + " duration=60");
        }
        if (pauseStarted && !pauseFinished && world.getTotalWorldTime() >= resumeWorldTick) {
            behavior(probe.actions.size() == 1, "ALTERNATING sitting pauses all edible actions");
            probe.maid.setSitting(false);
            pauseFinished = true;
            record("ALTERNATING RESUME tick=" + elapsed());
        }
        if (probe.actions.size() >= 2) {
            long gap = probe.actionTicks.get(1) - probe.actionTicks.get(0);
            behavior(gap >= 960 && gap <= 980, "ALTERNATING successful-search cooldown includes the 60-tick pause");
            behavior(
                probe.maid.getFavorability() == probe.initialFavorability + 2,
                "ALTERNATING placement during reward cooldown does not grant extra favorability");
            behavior(
                !probe.maid.canTakeEdibleBlock(),
                "ALTERNATING placement proceeds while reward cooldown is active");
        }
        if (probe.actions.size() >= 3 && !phaseSwitched) {
            long gap = probe.actionTicks.get(2) - probe.actionTicks.get(1);
            behavior(gap >= 900 && gap <= 920, "ALTERNATING next steal waits the 900-tick success cooldown");
            behavior(
                probe.maid.getFavorability() == probe.initialFavorability + 2,
                "ALTERNATING second consume cannot grant reward during the 3600-tick reward cooldown");
            behavior(!probe.maid.canTakeEdibleBlock(), "ALTERNATING second consumption still has a reward cooldown");
            behavior(
                probe.maid.getMaidInventory()
                    .getStackInSlot(FOOD_SLOT) != null
                    && probe.maid.getMaidInventory()
                        .getStackInSlot(FOOD_SLOT).stackSize == 1,
                "ALTERNATING exactly one placement token is consumed");
            // Only this maid changes phase; the other DAY probes remain in WORK at day time 9000.
            phaseSwitched = true;
            phaseSwitchTick = elapsed();
            world.setWorldTime(9000L);
            probe.maid.setSchedule(MaidSchedule.NIGHT);
            record("ALTERNATING PHASE_SWITCH tick=" + elapsed() + " from=WORK to=IDLE next=PLACE");
        }
        if (phaseSwitched) {
            behavior(
                probe.actions.size() >= 4 || elapsed() - phaseSwitchTick < 100,
                "ALTERNATING independent IDLE cooldown permits its first search promptly");
            if (probe.actions.size() >= 4) {
                behavior(
                    probe.actionTicks.get(3) - phaseSwitchTick < 100,
                    "ALTERNATING IDLE cooldown is independent from the active WORK cooldown");
                behavior(
                    probe.maid.getMaidInventory()
                        .getStackInSlot(FOOD_SLOT) == null,
                    "ALTERNATING shared action state switches the first IDLE operation to PLACE");
                behavior(
                    probe.maid.getFavorability() == probe.initialFavorability + 2 && !probe.maid.canTakeEdibleBlock(),
                    "ALTERNATING phase change does not bypass the reward cooldown");
                complete(
                    probe,
                    "actions=" + probe.actions
                        + " ticks="
                        + probe.actionTicks
                        + " paused=60 rewardDelta=2 sharedAction=true separatePhaseCooldowns=true");
            }
        }
    }

    private void checkCake() {
        Probe probe = cake;
        if (probe.complete) return;
        if (world.getBlock(probe.placeX, Y, probe.z) != Blocks.cake) return;
        if (probe.placedTick < 0) {
            probe.placedTick = elapsed();
            long firstSteal = firstSearch(probe, "STEAL");
            behavior(firstSteal >= 0, "CAKE initial attempt searches to steal before attempting placement");
            long delay = elapsed() - firstSteal;
            cakeFailedRetry = delay;
            behavior(
                delay >= 900 && delay <= 1810,
                "CAKE failed initial steal retains its random 900..1799 retry interval");
            behavior(
                !probe.goal.continueExecuting() && probe.maid.getNavigator()
                    .noPath(),
                "CAKE placement ends its target and navigation immediately");
            behavior(
                probe.maid.getMaidInventory()
                    .getStackInSlot(FOOD_SLOT) == null,
                "CAKE placement consumes exactly the carried cake");
            record(
                "CAKE PLACED tick=" + elapsed()
                    + " firstSteal="
                    + firstSteal
                    + " retryDelay="
                    + delay
                    + " metadata="
                    + world.getBlockMetadata(probe.placeX, Y, probe.z));
        }
        behavior(
            world.getBlockMetadata(probe.placeX, Y, probe.z) == 0,
            "CAKE is not consumed in the placement operation");
        behavior(
            probe.maid.getFavorability() == probe.initialFavorability && probe.maid.canTakeEdibleBlock(),
            "CAKE placement does not start a consumption reward cooldown");
        if (elapsed() - probe.placedTick >= 20) complete(probe, "cakeMetadata=0 untouchedTicks=20 placementOnly=true");
    }

    private void checkConsumeFalse() {
        Probe probe = rejectedConsume;
        if (probe.complete) return;
        behavior(
            probe.maid.getFavorability() == probe.initialFavorability && probe.maid.canTakeEdibleBlock(),
            "CONSUME_FALSE grants no reward or reward cooldown");
        if (probe.searchActions.size() >= 2) {
            behavior(
                "STEAL".equals(probe.searchActions.get(0)) && "PLACE".equals(probe.searchActions.get(1)),
                "CONSUME_FALSE moves from initial steal to placement-only search");
            long gap = probe.searchTicks.get(1) - probe.searchTicks.get(0);
            behavior(gap >= 900 && gap <= 920, "CONSUME_FALSE successful selected target still gets the 900 cooldown");
        }
        if (probe.searchActions.size() >= 3) {
            behavior(
                "STEAL".equals(probe.searchActions.get(2)),
                "CONSUME_FALSE failed placement switches back next time");
            long gap = probe.searchTicks.get(2) - probe.searchTicks.get(1);
            if (consumeFalseFailedRetry < 0) {
                consumeFalseFailedRetry = gap;
                record("CONSUME_FALSE FAILED_RETRY interval=" + gap);
            }
            behavior(gap >= 900 && gap <= 1810, "CONSUME_FALSE failed placement preserves random retry interval");
        }
        if (probe.actions.size() >= 2 && elapsed() - probe.actionTicks.get(1) >= 20) {
            behavior(
                probe.actions.size() == 2 && "STEAL".equals(probe.actions.get(0))
                    && "STEAL".equals(probe.actions.get(1)),
                "CONSUME_FALSE extension is invoked once for each selected target");
            behavior(
                world.getBlock(probe.foodX, Y, probe.z) == Blocks.melon_block,
                "CONSUME_FALSE callback leaves the real block intact");
            complete(
                probe,
                "searchActions=" + probe.searchActions
                    + " searchTicks="
                    + probe.searchTicks
                    + " calls="
                    + probe.actionTicks
                    + " result=false");
        }
    }

    private void checkPlaceFalse() {
        Probe probe = rejectedPlace;
        if (probe.complete || probe.actions.isEmpty()) return;
        behavior(
            probe.actions.size() == 1 && "PLACE".equals(probe.actions.get(0)),
            "PLACE_FALSE extension is invoked only once for the selected target");
        long firstSteal = firstSearch(probe, "STEAL");
        long gap = probe.actionTicks.get(0) - firstSteal;
        if (placeFalseFailedRetry < 0) {
            placeFalseFailedRetry = gap;
            record("PLACE_FALSE FAILED_RETRY interval=" + gap);
        }
        behavior(
            firstSteal >= 0 && gap >= 900 && gap <= 1810,
            "PLACE_FALSE initial failed steal precedes delayed placement");
        behavior(
            world.isAirBlock(probe.placeX, Y, probe.z) && probe.maid.getMaidInventory()
                .getStackInSlot(FOOD_SLOT).stackSize == 2,
            "PLACE_FALSE callback changes no real block or token count");
        behavior(
            probe.maid.getFavorability() == probe.initialFavorability && probe.maid.canTakeEdibleBlock(),
            "PLACE_FALSE grants no reward or reward cooldown");
        if (elapsed() - probe.actionTicks.get(0) >= 20) complete(probe, "calls=1 result=false untouchedTicks=20");
    }

    private static long firstSearch(Probe probe, String action) {
        for (int i = 0; i < probe.searchActions.size(); i++) {
            if (action.equals(probe.searchActions.get(i))) return probe.searchTicks.get(i);
        }
        return -1;
    }

    private void complete(Probe probe, String details) {
        probe.complete = true;
        probe.maid.setSitting(true);
        record(probe.name + " PASS " + details);
    }

    private String summary() {
        StringBuilder result = new StringBuilder();
        for (Probe probe : probes) {
            result.append(probe.name)
                .append(" actions=")
                .append(probe.actions)
                .append(" actionTicks=")
                .append(probe.actionTicks)
                .append(" searches=")
                .append(probe.searchActions)
                .append(" searchTicks=")
                .append(probe.searchTicks)
                .append(" position=")
                .append(probe.maid.posX)
                .append(',')
                .append(probe.maid.posY)
                .append(',')
                .append(probe.maid.posZ)
                .append(';');
        }
        return result.toString();
    }

    private void behavior(boolean condition, String label) {
        if (!condition && !violations.contains(label)) {
            violations.add(label);
            record("VIOLATION " + label);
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
            checkWorldProgress();
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private Probe findProbe(EntityMaid maid) {
        for (Probe probe : probes) if (probe.maid == maid) return probe;
        return null;
    }

    private final class CallbackEdible implements IMaidEdibleBlock {

        @Override
        public boolean shouldMoveTo(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            Probe probe = findProbe(maid);
            if (probe == null || probe.complete) return false;
            // The use callback rechecks exactly its selected food cell; only other cells prove a search traversal.
            boolean foodCell = y == Y && z == probe.z && (x == probe.foodX || x == probe.placeX);
            if (!foodCell) observeSearch(probe, "STEAL");
            return probe != cake && probe != rejectedPlace && foodCell && block == Blocks.melon_block;
        }

        @Override
        public int getFavorabilityPoints(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            return 2;
        }

        @Override
        public boolean consume(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            Probe probe = findProbe(maid);
            require(probe != null, "custom consume belongs to a real probe");
            boolean result = probe == alternating && world.setBlockToAir(x, y, z);
            callback(probe, "STEAL", x, z, result);
            return result;
        }

        @Override
        public boolean canPlaceAsFood(EntityMaid maid, ItemStack stack, int slotIndex) {
            Probe probe = findProbe(maid);
            return probe != null && !probe.complete
                && probe != cake
                && stack != null
                && stack.stackSize > 0
                && stack.getItem() == Items.stick;
        }

        @Override
        public boolean shouldPlaceTo(EntityMaid maid, int x, int y, int z, ItemStack stack) {
            Probe probe = findProbe(maid);
            if (probe == null || probe.complete) return false;
            observeSearch(probe, "PLACE");
            return probe != rejectedConsume && x == probe.placeX && y == Y && z == probe.z && world.isAirBlock(x, y, z);
        }

        @Override
        public boolean placeAsFood(EntityMaid maid, int x, int y, int z, ItemStack stack, int slotIndex) {
            Probe probe = findProbe(maid);
            require(probe != null, "custom placement belongs to a real probe");
            boolean result = probe == alternating && world.setBlock(x, y, z, Blocks.melon_block);
            if (result) maid.getMaidInventory()
                .decrStackSize(slotIndex, 1);
            callback(probe, "PLACE", x, z, result);
            return result;
        }
    }

    private static final class Probe {

        private final String name;
        private final EntityMaid maid;
        private final int x;
        private final int z;
        private final int foodX;
        private final int placeX;
        private final List<String> actions = new ArrayList<String>();
        private final List<Long> actionTicks = new ArrayList<Long>();
        private final List<String> searchActions = new ArrayList<String>();
        private final List<Long> searchTicks = new ArrayList<Long>();
        private EntityAIMaidEdible goal;
        private int initialEntityTick;
        private int initialFavorability;
        private long lastSearchTick = -1;
        private String lastSearchAction;
        private long lastCallbackTick = -1;
        private long placedTick = -1;
        private boolean complete;

        private Probe(String name, EntityMaid maid, int x, int z, int foodX, int placeX) {
            this.name = name;
            this.maid = maid;
            this.x = x;
            this.z = z;
            this.foodX = foodX;
            this.placeX = placeX;
        }
    }

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_EDIBLE_LIFECYCLE " + line);
    }

    private void finish(Throwable failure) {
        if (done) return;
        done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL tick=" + scenarioTicks + " " + failure + " summary=" + summary());
        }
        try {
            for (Probe probe : probes) probe.maid.setDead();
            for (ForgeChunkManager.Ticket ticket : chunkTickets) ForgeChunkManager.releaseTicket(ticket);
            if (failure == null)
                record("PASS registeredTask=true actualWorldTicks=true nativeNavigation=true probes=4");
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
