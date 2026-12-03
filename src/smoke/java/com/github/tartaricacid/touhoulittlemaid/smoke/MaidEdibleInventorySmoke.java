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
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAmbient;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidEdible;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockAction;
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

/** MIT. Native world-scheduled inventory and handler rechecks; no manual goal lifecycle or navigator replacement. */
@Mod(
    modid = "tlm_edible_inventory_smoke",
    name = "Maid edible inventory smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidEdibleInventorySmoke {

    private static final int Y = 80;
    private static final int BACKPACK = MaidInventory.EQUIPMENT_SLOTS;
    private static final int HIDDEN = MaidInventory.SIZE - 1;
    private static final int START_TICK = 40;
    private static final int SETTLE_TICKS = 25;
    private static final int COLLECT_FAILURE_TICKS = 120;
    private static final int TIMEOUT_TICKS = 200;
    private final List<Probe> probes = new ArrayList<Probe>();
    private final List<String> observations = new ArrayList<String>();
    private final List<String> violations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private long startWorldTick;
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
        MaidEdibleBlockManager.register(new TokenEdible("A", Items.stick, Blocks.melon_block, Blocks.brick_block, 2));
        MaidEdibleBlockManager.register(new TokenEdible("B", Items.paper, Blocks.pumpkin, Blocks.gold_block, 7));
        MaidEdibleBlockManager.register(new TokenEdible("C", Items.feather, Blocks.sponge, Blocks.iron_block, 11));
        // Also matches A, so a false first callback must not fall through to this implementation.
        MaidEdibleBlockManager.register(new TokenEdible("FALLBACK", Items.stick, Blocks.melon_block, Blocks.clay, 13));
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (savedTickets, loadedWorld) -> {
                for (ForgeChunkManager.Ticket ticket : savedTickets) ForgeChunkManager.releaseTicket(ticket);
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
        // Hodgepodge requires the complete range+16 search box. Three tickets hold 24/24/15 chunks.
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        for (int x = -1; x <= 7; x++) {
            for (int z = -1; z <= 5; z++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate fixture chunk ticket");
                    tickets.add(ticket);
                    held = 0;
                }
                world.theChunkProviderServer.loadChunk(x, z);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(x, z));
                held++;
            }
        }
        Probe main = create("MAIN_PRIORITY", Kind.ORDER, 30, 24, false, "A", 0, false);
        put(main, 0, Items.stick, 2);
        put(main, 1, Items.paper, 3);
        put(main, BACKPACK, Items.feather, 4);
        Probe off = create("OFF_PRIORITY", Kind.ORDER, 42, 24, false, "B", 1, false);
        put(off, 0, Items.flint, 2);
        put(off, 1, Items.paper, 3);
        put(off, BACKPACK, Items.stick, 4);
        put(create("ONLY_MAIN", Kind.ORDER, 54, 24, false, "A", 0, false), 0, Items.stick, 2);
        put(create("ONLY_OFF", Kind.ORDER, 66, 24, false, "B", 1, false), 1, Items.paper, 3);
        Probe backpack = create("BACKPACK_PRIORITY", Kind.ORDER, 78, 24, false, "A", BACKPACK, false);
        put(backpack, BACKPACK, Items.stick, 2);
        put(backpack, BACKPACK + 1, Items.paper, 3);
        Probe excluded = create("EXCLUDED_SLOTS", Kind.EXCLUDED, 90, 24, false, "none", -1, false);
        for (int slot = MaidInventory.HEAD; slot <= MaidInventory.FEET; slot++) put(excluded, slot, Items.stick, 2);
        put(excluded, HIDDEN, Items.paper, 3);
        require(excluded.maid.getAvailableBackpackIndex() <= HIDDEN, "hidden physical slot is beyond current capacity");
        NBTTagCompound saved = new NBTTagCompound();
        excluded.maid.writeEntityToNBT(saved);
        excluded.maid.readEntityFromNBT(saved);
        for (int slot = MaidInventory.HEAD; slot <= MaidInventory.FEET; slot++) {
            require(count(excluded, slot) == 2, "armor token survives actual NBT restore in physical slot " + slot);
        }
        require(count(excluded, HIDDEN) == 3, "capacity-hidden token survives actual NBT restore");
        record(
            "EXCLUDED_PREP capacity=" + excluded.maid.getAvailableBackpackIndex()
                + " presentSlots=2,3,4,5,"
                + HIDDEN
                + " nbtRoundTrip=true");
        put(create("SWAP_ITEM", Kind.SWAP_ITEM, 30, 40, true, "B", 1, false), BACKPACK, Items.stick, 2);
        create("SWAP_BLOCK", Kind.SWAP_BLOCK, 42, 40, true, "B", -1, true);
        Probe placeFalse = create("PLACE_FIRST_FALSE", Kind.PLACE_FALSE, 54, 40, false, "A", BACKPACK, false);
        put(placeFalse, BACKPACK, Items.stick, 2);
        put(placeFalse, BACKPACK + 1, Items.paper, 3);
        create("CONSUME_FIRST_FALSE", Kind.CONSUME_FALSE, 66, 40, false, "A", -1, true);
        put(create("PLACE_WAIT", Kind.PLACE_WAIT, 78, 40, true, "B", 1, false), BACKPACK, Items.stick, 2);
        create("CONSUME_WAIT", Kind.CONSUME_WAIT, 90, 40, true, "B", -1, true);
        create("ACTION_WAIT", Kind.ACTION_WAIT, 30, 56, true, "B", 1, true);
        put(
            create("SEARCH_HANDLER_BRIDGE", Kind.BRIDGE, 42, 56, false, "A", BACKPACK, false),
            BACKPACK,
            Items.stick,
            2);
        for (Probe probe : probes) {
            for (int slot = 0; slot < MaidInventory.SIZE; slot++) probe.initialCounts[slot] = count(probe, slot);
        }
        started = true;
        record(
            "START case=" + System.getProperty("tlm.edible.inventory.case", "fixed")
                + " seed="
                + Long.getLong("tlm.edible.inventory.seed", 0L)
                + " probes="
                + probes.size());
    }

    private Probe create(String name, Kind kind, int x, int z, boolean remote, String handler, int slot,
        boolean steal) {
        for (int blockX = x - 2; blockX <= x + 6; blockX++) {
            for (int blockZ = z - 2; blockZ <= z + 2; blockZ++) {
                world.setBlock(blockX, Y - 1, blockZ, Blocks.stone);
                for (int y = Y; y <= Y + 5; y++) world.setBlock(blockX, y, blockZ, Blocks.air);
            }
        }
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x + 0.5D, Y, z + 0.5D);
        maid.setTamed(true);
        maid.setFavorability(64);
        maid.setMaidBackpackId("small_backpack");
        maid.setHomeMode(true);
        maid.setPickupEnabled(false);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setSitting(true);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.edible.inventory.seed", 0L) + probes.size());
        for (int inventorySlot = 0; inventorySlot < MaidInventory.SIZE; inventorySlot++) {
            maid.getMaidInventory()
                .setInventorySlotContents(inventorySlot, null);
        }
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            if (entry.action instanceof EntityAIMaidAmbient) maid.tasks.removeTask(entry.action);
        }
        require(maid.setTask(TaskIdle.ID), "select quiet native task");
        maid.forceSpawn = true;
        require(world.spawnEntityInWorld(maid), "spawn real fixture maid");
        Probe probe = new Probe(name, kind, maid, x, z, remote ? x + 4 : x + 1, handler, slot, steal, remote);
        probes.add(probe);
        if (steal) world.setBlock(probe.targetX, Y, z, Blocks.melon_block);
        return probe;
    }

    private static void put(Probe probe, int slot, Item item, int amount) {
        probe.maid.getMaidInventory()
            .setInventorySlotContents(slot, new ItemStack(item, amount));
        require(count(probe, slot) == amount, "actual token exists in physical slot " + slot);
    }

    private void startAction() {
        startWorldTick = world.getTotalWorldTime();
        for (Probe probe : probes) {
            require(
                probe.maid.isTamed() && probe.maid.isHomeMode(),
                probe.name + " has the native search prerequisites");
            require(probe.maid.onGround, probe.name + " settles on native floor collision");
            checkChunks(probe);
            probe.goal = findGoal(probe.maid);
            require(probe.goal != null, probe.name + " retains the registered production edible goal");
            require(
                probe.maid.getBrain()
                    .getActivity() == MaidActivity.RIDE_WORK,
                probe.name + " prepares seated");
            probe.startEntityTick = probe.maid.ticksExisted;
            probe.initialFavorability = probe.maid.getFavorability();
            if (!probe.steal) {
                // This setup isolates PLACE inventory matching; first-operation alternation is tested separately.
                probe.maid.getBrain()
                    .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
            }
            if (probe.remote) {
                PathEntity path = probe.maid.getNavigator()
                    .getPathToXYZ(probe.targetX + 0.5D, Y, probe.z + 0.5D);
                require(path != null && path.getFinalPathPoint() != null, probe.name + " has a native route");
                require(distance(probe) > 2.25D, probe.name + " requires genuine walking");
            }
        }
        scenarioTicks = 0;
        actionStarted = true;
        for (Probe probe : probes) probe.maid.setSitting(false);
        record("ACTION_START PLACE_setup=preseed_TRY_STEAL initialAlternationNotUnderTest=true");
    }

    private static EntityAIMaidEdible findGoal(EntityMaid maid) {
        EntityAIMaidEdible found = null;
        for (EntityAITasks.EntityAITaskEntry entry : maid.tasks.taskEntries) {
            if (entry.action instanceof EntityAIMaidEdible) {
                require(found == null, "only one production edible goal");
                found = (EntityAIMaidEdible) entry.action;
            }
        }
        return found;
    }

    private void checkChunks(Probe probe) {
        int x = MathHelper.floor_double(probe.maid.posX);
        int y = MathHelper.floor_double(probe.maid.posY + 1.0D);
        int z = MathHelper.floor_double(probe.maid.posZ);
        int margin = (int) (probe.maid.getNavigator()
            .getPathSearchRange() + 16.0F);
        require(
            world.checkChunksExist(x - margin, y - margin, z - margin, x + margin, y + margin, z + margin),
            probe.name + " complete Hodgepodge navigation search box is loaded");
    }

    private long elapsed() {
        return world.getTotalWorldTime() - startWorldTick;
    }

    private static double distance(Probe probe) {
        return probe.maid.getDistanceSq(probe.targetX + 0.5D, Y + 0.5D, probe.z + 0.5D);
    }

    private void interveneAfterWalking(Probe probe) {
        if (!probe.remote || probe.intervened) return;
        if (!probe.maid.getNavigator()
            .noPath()) {
            if (!probe.sawPath) {
                PathPoint end = probe.maid.getNavigator()
                    .getPath()
                    .getFinalPathPoint();
                record(
                    probe.name + " NATIVE_PATH tick="
                        + elapsed()
                        + " end="
                        + (end == null ? "none" : end.xCoord + "," + end.yCoord + "," + end.zCoord));
            }
            probe.sawPath = true;
        }
        double moved = probe.maid.getDistanceSq(probe.x + 0.5D, Y, probe.z + 0.5D);
        if (!probe.sawPath || moved <= 0.16D || distance(probe) <= 2.25D) return;
        switch (probe.kind) {
            case SWAP_ITEM:
                probe.maid.getMaidInventory()
                    .setInventorySlotContents(BACKPACK, null);
                put(probe, MaidInventory.OFF_HAND, Items.paper, 3);
                break;
            case SWAP_BLOCK:
                require(world.setBlock(probe.targetX, Y, probe.z, Blocks.pumpkin), "replace selected A block by B");
                break;
            case PLACE_WAIT:
                probe.maid.getMaidInventory()
                    .setInventorySlotContents(BACKPACK, null);
                break;
            case CONSUME_WAIT:
                require(world.setBlock(probe.targetX, Y, probe.z, Blocks.stone), "temporarily remove edible matching");
                break;
            case ACTION_WAIT:
                probe.maid.getBrain()
                    .eraseMemory(MaidBrain.EDIBLE_BLOCK_ACTION);
                break;
            default:
                throw new AssertionError("unknown walking intervention");
        }
        probe.intervened = true;
        record(
            probe.name + " INTERVENTION tick="
                + elapsed()
                + " movedSq="
                + moved
                + " targetDistanceSq="
                + distance(probe)
                + " physicalBackpack="
                + count(probe, BACKPACK)
                + " offHand="
                + count(probe, MaidInventory.OFF_HAND));
    }

    private void checkWaiting(Probe probe) {
        if (!probe.kind.waiting || !probe.intervened || probe.restored || distance(probe) > 2.25D) return;
        if (probe.waitStart < 0) {
            probe.waitStart = elapsed();
            record(probe.name + " ARRIVED_WAIT tick=" + elapsed());
        }
        behavior(probe.calls.isEmpty(), probe.name + " performs no callback while no current match exists");
        behavior(probe.goal.continueExecuting(), probe.name + " retains its selected target during no-match interval");
        if (probe.kind == Kind.ACTION_WAIT) {
            behavior(
                world.getBlock(probe.targetX, Y, probe.z) == Blocks.melon_block,
                "ACTION_WAIT missing action never consumes the cached A block");
        }
        if (elapsed() - probe.waitStart < 12) return;
        if (probe.kind == Kind.CONSUME_WAIT) {
            require(world.setBlock(probe.targetX, Y, probe.z, Blocks.pumpkin), "restore current B edible block");
        } else {
            put(probe, MaidInventory.OFF_HAND, Items.paper, 3);
            if (probe.kind == Kind.ACTION_WAIT) {
                probe.maid.getBrain()
                    .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_PLACE);
            }
        }
        probe.restored = true;
        probe.restoreTick = elapsed();
        record(
            probe.name + " RESTORE tick="
                + elapsed()
                + " waited="
                + (elapsed() - probe.waitStart)
                + " expectedHandler=B withoutNewSearch=true");
    }

    private void checkProbe(Probe probe) {
        if (probe.complete) return;
        require(probe.maid.isEntityAlive(), probe.name + " remains alive");
        checkChunks(probe);
        require(
            probe.maid.getBrain()
                .getActivity() == MaidActivity.WORK,
            probe.name + " stays in WORK");
        interveneAfterWalking(probe);
        checkWaiting(probe);
        if (probe.remote && !probe.intervened && elapsed() >= 40) {
            behavior(false, probe.name + " obtains a real walking interval before reaching its target");
        }
        if (probe.kind == Kind.EXCLUDED) {
            behavior(
                probe.calls.isEmpty() && probe.forbiddenChecks == 0,
                "EXCLUDED_SLOTS armor and capacity-hidden items never enter eligible matching");
            for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
                behavior(
                    count(probe, slot) == probe.initialCounts[slot],
                    "EXCLUDED_SLOTS preserves all physical tokens");
            }
            if (elapsed() >= 80) complete(probe, "storedArmor=2,3,4,5 storedHidden=" + HIDDEN + " callbacks=0");
            return;
        }
        if (probe.calls.isEmpty()) {
            if (probe.restored && elapsed() - probe.restoreTick > 6) {
                behavior(
                    false,
                    probe.name + " resumes current target within six ticks rather than a 900-tick re-search");
            } else if (!probe.kind.waiting && elapsed() >= 60) {
                behavior(false, probe.name + " executes the expected current eligible callback promptly");
            }
            return;
        }
        Call call = probe.calls.get(0);
        behavior(probe.calls.size() == 1, probe.name + " stops after the first matching callback, including false");
        behavior(
            probe.expectedHandler.equals(call.handler) && probe.expectedSlot == call.slot,
            probe.name + " uses expected current handler and physical inventory slot");
        boolean expectedConsume = probe.steal && probe.kind != Kind.ACTION_WAIT;
        behavior(call.consume == expectedConsume, probe.name + " executes the current Brain action");
        boolean expectedSuccess = probe.kind != Kind.PLACE_FALSE && probe.kind != Kind.CONSUME_FALSE;
        behavior(call.result == expectedSuccess, probe.name + " preserves extension callback result");
        behavior(
            !probe.goal.continueExecuting() && probe.maid.getNavigator()
                .noPath(),
            probe.name + " matching callback clears target and path once");
        if (probe.remote) behavior(probe.sawPath && probe.intervened, probe.name + " rechecks after genuine walking");
        if (probe.kind.waiting) {
            behavior(
                probe.restored && call.tick > probe.restoreTick && call.tick - probe.restoreTick <= 6,
                probe.name + " resumes only after the twelve-tick no-match interval");
        }
        int reward = expectedConsume && expectedSuccess ? 7 : 0;
        behavior(
            probe.maid.getFavorability() == probe.initialFavorability + reward,
            probe.name + " rewards the currently matched handler only");
        if (probe.kind == Kind.ORDER || probe.kind == Kind.PLACE_FALSE || probe.kind == Kind.BRIDGE) {
            for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
                int expected = probe.initialCounts[slot] - (expectedSuccess && slot == probe.expectedSlot ? 1 : 0);
                behavior(count(probe, slot) == expected, probe.name + " decrements only the selected physical slot");
            }
        }
        if (probe.kind == Kind.SWAP_ITEM || probe.kind == Kind.PLACE_WAIT || probe.kind == Kind.ACTION_WAIT) {
            behavior(
                count(probe, BACKPACK) == 0 && count(probe, MaidInventory.OFF_HAND) == 2,
                probe.name + " consumes current offhand B rather than the removed backpack A");
        }
        Block expectedBlock = expectedConsume ? (expectedSuccess ? Blocks.air : Blocks.melon_block)
            : expectedSuccess ? placedBlock(probe.expectedHandler) : Blocks.air;
        behavior(
            world.getBlock(probe.targetX, Y, probe.z) == expectedBlock,
            probe.name + " produces the current callback's actual block outcome");
        if (probe.kind == Kind.BRIDGE) behavior(
            probe.bridgeChecks > 0,
            "SEARCH_HANDLER_BRIDGE accepts a location from the non-placeable B implementation");
        if (elapsed() - call.tick >= 12) complete(
            probe,
            "handler=" + call.handler
                + " physicalSlot="
                + call.slot
                + " callbackTick="
                + call.tick
                + " false="
                + !call.result
                + " rewardDelta="
                + reward);
    }

    private static Block placedBlock(String handler) {
        if ("A".equals(handler)) return Blocks.brick_block;
        if ("B".equals(handler)) return Blocks.gold_block;
        if ("C".equals(handler)) return Blocks.iron_block;
        return Blocks.clay;
    }

    private static int count(Probe probe, int slot) {
        ItemStack stack = probe.maid.getMaidInventory()
            .getStackInSlot(slot);
        return stack == null ? 0 : stack.stackSize;
    }

    private Probe find(EntityMaid maid) {
        for (Probe probe : probes) if (probe.maid == maid) return probe;
        return null;
    }

    private void complete(Probe probe, String detail) {
        probe.complete = true;
        probe.maid.setSitting(true);
        record(probe.name + " PASS " + detail);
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
            for (Probe probe : probes) checkProbe(probe);
            if (!violations.isEmpty() && elapsed() >= COLLECT_FAILURE_TICKS) {
                throw new AssertionError("current inventory/matching violations=" + violations);
            }
            boolean all = true;
            for (Probe probe : probes) all &= probe.complete;
            if (all) {
                require(violations.isEmpty(), "no behavior violations");
                require(elapsed() == scenarioTicks, "actual world ticks advance");
                for (Probe probe : probes) require(
                    probe.maid.ticksExisted - probe.startEntityTick == scenarioTicks,
                    probe.name + " actual entity ticks match world ticks");
                record("WORLD_PASS worldTickDelta=" + elapsed() + " actualEntityTicks=true probes=" + probes.size());
                finish(null);
                return;
            }
            require(scenarioTicks < TIMEOUT_TICKS, "all current-inventory probes complete before cooldown re-search");
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private final class TokenEdible implements IMaidEdibleBlock {

        private final String id;
        private final Item token;
        private final Block food;
        private final Block placed;
        private final int points;

        private TokenEdible(String id, Item token, Block food, Block placed, int points) {
            this.id = id;
            this.token = token;
            this.food = food;
            this.placed = placed;
            this.points = points;
        }

        private boolean target(Probe probe, int x, int y, int z) {
            return x == probe.targetX && y == Y && z == probe.z;
        }

        @Override
        public boolean shouldMoveTo(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            Probe probe = find(maid);
            return probe != null && !probe.complete && target(probe, x, y, z) && block == food;
        }

        @Override
        public int getFavorabilityPoints(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            Probe probe = find(maid);
            behavior(probe != null && block == food, "favorability callback receives current matched block state");
            record((probe == null ? "unknown" : probe.name) + " FAVORABILITY handler=" + id + " points=" + points);
            return points;
        }

        @Override
        public boolean consume(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            Probe probe = find(maid);
            require(probe != null, "consume callback belongs to a fixture maid");
            boolean result = !(probe.kind == Kind.CONSUME_FALSE && "A".equals(id)) && world.setBlockToAir(x, y, z);
            addCall(probe, true, -1, result, x, y, z);
            return result;
        }

        @Override
        public boolean canPlaceAsFood(EntityMaid maid, ItemStack stack, int slotIndex) {
            Probe probe = find(maid);
            if (probe == null || probe.complete) return false;
            if (probe.kind == Kind.EXCLUDED && (slotIndex >= MaidInventory.HEAD && slotIndex <= MaidInventory.FEET
                || slotIndex >= maid.getAvailableBackpackIndex())) {
                probe.forbiddenChecks++;
            }
            return stack != null && stack.stackSize > 0 && stack.getItem() == token;
        }

        @Override
        public boolean shouldPlaceTo(EntityMaid maid, int x, int y, int z, ItemStack stack) {
            Probe probe = find(maid);
            if (probe == null || probe.complete || !target(probe, x, y, z) || !world.isAirBlock(x, y, z)) return false;
            if (probe.kind == Kind.BRIDGE) {
                if ("B".equals(id) && stack != null && stack.getItem() == Items.stick) {
                    probe.bridgeChecks++;
                    record("SEARCH_HANDLER_BRIDGE POSITION handler=B canPlaceCurrentStack=false tick=" + elapsed());
                    return true;
                }
                return false;
            }
            return stack != null && stack.getItem() == token;
        }

        @Override
        public boolean placeAsFood(EntityMaid maid, int x, int y, int z, ItemStack stack, int slotIndex) {
            Probe probe = find(maid);
            require(probe != null, "placement callback belongs to a fixture maid");
            boolean result = !(probe.kind == Kind.PLACE_FALSE && "A".equals(id)) && world.setBlock(x, y, z, placed);
            if (result) maid.getMaidInventory()
                .decrStackSize(slotIndex, 1);
            addCall(probe, false, slotIndex, result, x, y, z);
            return result;
        }

        private void addCall(Probe probe, boolean consume, int slot, boolean result, int x, int y, int z) {
            probe.calls.add(new Call(id, consume, slot, result, elapsed()));
            behavior(target(probe, x, y, z), probe.name + " operates on the originally selected target position");
            record(
                probe.name + " CALLBACK handler="
                    + id
                    + " operation="
                    + (consume ? "CONSUME" : "PLACE")
                    + " physicalSlot="
                    + slot
                    + " result="
                    + result
                    + " tick="
                    + elapsed()
                    + " target="
                    + x
                    + ','
                    + y
                    + ','
                    + z
                    + " rewardBefore="
                    + probe.maid.getFavorability());
        }
    }

    private enum Kind {

        ORDER(false),
        EXCLUDED(false),
        SWAP_ITEM(false),
        SWAP_BLOCK(false),
        PLACE_FALSE(false),
        CONSUME_FALSE(false),
        PLACE_WAIT(true),
        CONSUME_WAIT(true),
        ACTION_WAIT(true),
        BRIDGE(false);

        private final boolean waiting;

        Kind(boolean waiting) {
            this.waiting = waiting;
        }
    }

    private static final class Probe {

        private final String name;
        private final Kind kind;
        private final EntityMaid maid;
        private final int x;
        private final int z;
        private final int targetX;
        private final String expectedHandler;
        private final int expectedSlot;
        private final boolean steal;
        private final boolean remote;
        private final List<Call> calls = new ArrayList<Call>();
        private final int[] initialCounts = new int[MaidInventory.SIZE];
        private EntityAIMaidEdible goal;
        private int initialFavorability;
        private int startEntityTick;
        private int forbiddenChecks;
        private int bridgeChecks;
        private long waitStart = -1;
        private long restoreTick = -1;
        private boolean sawPath;
        private boolean intervened;
        private boolean restored;
        private boolean complete;

        private Probe(String name, Kind kind, EntityMaid maid, int x, int z, int targetX, String handler, int slot,
            boolean steal, boolean remote) {
            this.name = name;
            this.kind = kind;
            this.maid = maid;
            this.x = x;
            this.z = z;
            this.targetX = targetX;
            this.expectedHandler = handler;
            this.expectedSlot = slot;
            this.steal = steal;
            this.remote = remote;
        }
    }

    private static final class Call {

        private final String handler;
        private final boolean consume;
        private final int slot;
        private final boolean result;
        private final long tick;

        private Call(String handler, boolean consume, int slot, boolean result, long tick) {
            this.handler = handler;
            this.consume = consume;
            this.slot = slot;
            this.result = result;
            this.tick = tick;
        }
    }

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_EDIBLE_INVENTORY " + line);
    }

    private void finish(Throwable failure) {
        if (done) return;
        done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL tick=" + scenarioTicks + " " + failure);
            for (Probe probe : probes) record(
                probe.name + " FINAL calls="
                    + probe.calls.size()
                    + " sawPath="
                    + probe.sawPath
                    + " intervened="
                    + probe.intervened
                    + " waitStart="
                    + probe.waitStart
                    + " restoreTick="
                    + probe.restoreTick
                    + " position="
                    + probe.maid.posX
                    + ','
                    + probe.maid.posY
                    + ','
                    + probe.maid.posZ);
        }
        try {
            for (Probe probe : probes) probe.maid.setDead();
            for (ForgeChunkManager.Ticket ticket : tickets) ForgeChunkManager.releaseTicket(ticket);
            if (failure == null)
                record("PASS registeredTask=true actualWorldTicks=true nativeNavigation=true probes=14");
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
