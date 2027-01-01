package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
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
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Native scheduled default-placement probes, with a separately labelled direct default-API matrix. */
@Mod(
    modid = "tlm_edible_default_smoke",
    name = "Maid edible default smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidEdibleDefaultSmoke {

    private static final int Y = 80;
    private static final int SOURCE = MaidInventory.EQUIPMENT_SLOTS;
    private static final UUID OWNER = UUID.fromString("c705d5a1-61fe-4eec-9a7e-7330e925c084");
    private static MaidEdibleDefaultSmoke instance;
    private static HookBlock hookBlock;
    private static Item hookItem;
    private final List<Probe> probes = new ArrayList<Probe>();
    private final List<HookCall> hooks = new ArrayList<HookCall>();
    private final List<String> observations = new ArrayList<String>();
    private final List<String> violations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private final DefaultEdible edible = new DefaultEdible();
    private WorldServer world;
    private EntityMaid matrixMaid;
    private HookCall currentHook;
    private long startWorldTick;
    private int serverTicks;
    private int setupTicks;
    private int actionTicks;
    private int matrixCases;
    private boolean setup;
    private boolean actionStarted;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        instance = this;
        hookBlock = new HookBlock();
        GameRegistry.registerBlock(hookBlock, HookItem.class, "default_food_probe");
        hookItem = Item.getItemFromBlock(hookBlock);
        require(hookItem instanceof HookItem, "registered real custom ItemBlock");
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MaidEdibleBlockManager.register(edible);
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
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        for (int x = -1; x <= 7; x++) {
            for (int z = -1; z <= 5; z++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate complete navigation-box chunk ticket");
                    tickets.add(ticket);
                    held = 0;
                }
                world.theChunkProviderServer.loadChunk(x, z);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(x, z));
                held++;
            }
        }
        create("NATIVE_MAIN", 30, MaidInventory.MAIN_HAND, 2);
        create("NATIVE_OFF", 42, MaidInventory.OFF_HAND, 3);
        create("NATIVE_BACKPACK", 54, SOURCE, 4);
        matrixMaid = prepareMaid(100, 24);
        setup = true;
        record(
            "START case=" + System.getProperty("tlm.edible.default.case", "fixed")
                + " seed="
                + Long.getLong("tlm.edible.default.seed", 0L)
                + " nativeProbes=3 forcedChunks=63");
    }

    private EntityMaid prepareMaid(int x, int z) {
        for (int blockX = x - 2; blockX <= x + 6; blockX++) {
            for (int blockZ = z - 2; blockZ <= z + 2; blockZ++) {
                world.setBlock(blockX, Y - 1, blockZ, Blocks.stone);
                for (int y = Y; y <= Y + 5; y++) world.setBlock(blockX, y, blockZ, Blocks.air);
            }
        }
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x + 0.5D, Y, z + 0.5D);
        maid.rotationYaw = 37.0F;
        maid.setTamed(true);
        maid.func_152115_b(OWNER.toString());
        maid.setFavorability(64);
        maid.setMaidBackpackId("small_backpack");
        maid.setHomeMode(true);
        maid.setPickupEnabled(false);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setSitting(true);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.edible.default.seed", 0L) + probes.size());
        clear(maid);
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            if (entry.action instanceof EntityAIMaidAmbient) maid.tasks.removeTask(entry.action);
        }
        require(maid.setTask(TaskIdle.ID), "prepare quiet native task");
        maid.forceSpawn = true;
        require(world.spawnEntityInWorld(maid), "spawn actual server-ticked maid");
        return maid;
    }

    private void create(String name, int x, int slot, int amount) {
        EntityMaid maid = prepareMaid(x, 24);
        Probe probe = new Probe(name, maid, x, x + 4, slot);
        probes.add(probe);
        world.setBlock(probe.targetX, Y - 1, 24, ModBlocks.SNACK_CABINET);
        require(world.getBlock(probe.targetX, Y - 1, 24) == ModBlocks.SNACK_CABINET, name + " real snack stand");
        put(maid, 0, new ItemStack(Items.feather, 4));
        put(maid, 1, new ItemStack(Items.flint, 5));
        put(maid, SOURCE, new ItemStack(Items.paper, 6));
        put(maid, slot, token(name, maid, amount, 4));
        for (int i = 0; i < MaidInventory.SIZE; i++) probe.initialCounts[i] = count(maid, i);
    }

    private static ItemStack token(String name, EntityMaid maid, int amount, int damage) {
        ItemStack stack = new ItemStack(hookItem, amount, damage);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Proof", name);
        tag.setString(
            "Maid",
            maid.getUniqueID()
                .toString());
        stack.setTagCompound(tag);
        return stack;
    }

    private static void clear(EntityMaid maid) {
        for (int slot = 0; slot < MaidInventory.SIZE; slot++) maid.getMaidInventory()
            .setInventorySlotContents(slot, null);
    }

    private static void put(EntityMaid maid, int slot, ItemStack stack) {
        maid.getMaidInventory()
            .setInventorySlotContents(slot, stack);
        require(
            maid.getMaidInventory()
                .getStackInSlot(slot) == stack,
            "store actual physical source " + slot);
    }

    private static int count(EntityMaid maid, int slot) {
        ItemStack stack = maid.getMaidInventory()
            .getStackInSlot(slot);
        return stack == null ? 0 : stack.stackSize;
    }

    private void checkChunks(EntityMaid maid) {
        int x = MathHelper.floor_double(maid.posX);
        int y = MathHelper.floor_double(maid.posY + 1.0D);
        int z = MathHelper.floor_double(maid.posZ);
        int margin = (int) (maid.getNavigator()
            .getPathSearchRange() + 16.0F);
        require(
            world.checkChunksExist(x - margin, y - margin, z - margin, x + margin, y + margin, z + margin),
            "full Hodgepodge path search box remains loaded");
    }

    private void startAction() {
        startWorldTick = world.getTotalWorldTime();
        for (Probe probe : probes) {
            checkChunks(probe.maid);
            require(probe.maid.onGround, probe.name + " settled under native floor collision");
            require(
                probe.maid.getBrain()
                    .getActivity() == MaidActivity.RIDE_WORK,
                probe.name + " prepares seated");
            for (EntityAITasks.EntityAITaskEntry entry : probe.maid.tasks.taskEntries) {
                if (entry.action instanceof EntityAIMaidEdible) {
                    require(probe.goal == null, "single registered production edible goal");
                    probe.goal = (EntityAIMaidEdible) entry.action;
                }
            }
            require(probe.goal != null, "actual production edible goal remains registered");
            require(
                probe.maid.getNavigator()
                    .getPathToXYZ(probe.targetX + 0.5D, Y, 24.5D) != null,
                probe.name + " native target path exists");
            probe.startEntityTick = probe.maid.ticksExisted;
            probe.maid.getBrain()
                .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
        }
        record("API_MATRIX_START actualServerEndTick=true manualDefaultCalls=true nativeLifecycle=false");
        runMatrix();
        record("API_MATRIX_END cases=" + matrixCases + " violations=" + violations.size());
        actionTicks = 0;
        actionStarted = true;
        for (Probe probe : probes) probe.maid.setSitting(false);
        record("ACTION_START preseed_TRY_STEAL=true initialAlternationNotUnderTest=true nativeNavigation=true");
    }

    private long elapsed() {
        return world.getTotalWorldTime() - startWorldTick;
    }

    private void checkNative(Probe probe) {
        checkChunks(probe.maid);
        require(probe.maid.isEntityAlive(), probe.name + " stays alive");
        if (!probe.maid.getNavigator()
            .noPath() && !probe.sawPath) {
            probe.sawPath = true;
            record(probe.name + " NATIVE_PATH tick=" + elapsed());
        }
        if (probe.maid.getDistanceSq(probe.startX + 0.5D, Y, 24.5D) > 0.16D && !probe.walked) {
            probe.walked = true;
            record(probe.name + " WALKED tick=" + elapsed());
        }
        List<HookCall> calls = calls(probe.name);
        if (calls.isEmpty()) {
            if (elapsed() >= 45) check(false, probe.name + " reaches inherited default placement promptly");
            return;
        }
        HookCall call = calls.get(0);
        check(calls.size() == 1, probe.name + " exactly one dynamic ItemBlock callback");
        check(probe.sawPath && probe.walked, probe.name + " callback follows actual native walking");
        check(call.x == probe.targetX && call.y == Y && call.z == 24, probe.name + " uses selected target");
        validateHook(call, probe.name, 7, 1.0F, true);
        check(
            world.getBlock(probe.targetX, Y, 24) == hookBlock && world.getBlockMetadata(probe.targetX, Y, 24) == 7,
            probe.name + " actual metadata block placed");
        for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
            check(
                count(probe.maid, slot) == probe.initialCounts[slot] - (slot == probe.slot ? 1 : 0),
                probe.name + " decrements only physical source " + slot);
        }
        check(
            !probe.goal.continueExecuting() && probe.maid.getNavigator()
                .noPath(),
            probe.name + " finishes target and navigation");
        check(probe.maid.getFavorability() == 64, probe.name + " placement never awards stealing favorability");
        if (!probe.complete && elapsed() - call.tick >= 12) {
            probe.complete = true;
            probe.maid.setSitting(true);
            record(probe.name + " PASS source=" + probe.slot + " callbackTick=" + call.tick + " metadata=7 nbt=true");
        }
    }

    private List<HookCall> calls(String name) {
        List<HookCall> found = new ArrayList<HookCall>();
        for (HookCall call : hooks) if (name.equals(call.proof)) found.add(call);
        return found;
    }

    private void validateHook(HookCall call, String label, int metadata, float hitY, boolean placedBy) {
        check(call.count == 1, label + " hook receives exactly one actually extracted item");
        check(
            call.side == 1 && call.hitX == 0.5F && call.hitY == hitY && call.hitZ == 0.5F,
            label + " UP hit uses resolved-coordinate local position");
        check(
            call.metadata == metadata && call.shapeMetadata == metadata - 2,
            label + " dynamic item metadata and onBlockPlaced transformations execute");
        check(call.actor != null && call.actor.worldObj == world, label + " receives server-world placement actor");
        if (call.actor != null) {
            check(call.actorYaw == 180.0F, label + " fixed NORTH actor does not copy maid yaw");
            check(
                !call.actor.getUniqueID()
                    .toString()
                    .equals(call.maidUuid) && !OWNER.equals(call.actor.getUniqueID()),
                label + " actor does not impersonate maid or owner");
        }
        check(call.placedBy == (placedBy ? 1 : 0), label + " preserves placed-by callback boundary");
        if (placedBy) check(call.proof.equals(call.placedByProof), label + " actual source NBT reaches block callback");
    }

    private void floor(int x, int y, int z) {
        require(y >= 1 && y < 255, "ordinary matrix fixture height");
        world.setBlock(x, y - 1, z, Blocks.stone);
        world.setBlock(x, y, z, Blocks.air);
        world.setBlock(x, y + 1, z, Blocks.air);
        require(
            world.isAirBlock(x, y, z) && world.isAirBlock(x, y + 1, z),
            "matrix target and upper neighbor start empty");
    }

    private boolean invoke(String label, int x, int y, int z, int slot, ItemStack actual, ItemStack supplied) {
        matrixCases++;
        clear(matrixMaid);
        if (actual != null) put(matrixMaid, slot, actual);
        put(matrixMaid, MaidInventory.OFF_HAND, new ItemStack(Items.feather, 5));
        boolean result = edible.placeAsFood(matrixMaid, x, y, z, supplied, slot);
        check(count(matrixMaid, MaidInventory.OFF_HAND) == 5, label + " preserves other hand");
        record("API " + label + " result=" + result + " sourceCount=" + count(matrixMaid, slot));
        return result;
    }

    private void runMatrix() {
        int x = 30;
        int z = 64;
        floor(x, Y, z);
        ItemStack actual = token("API_ACTUAL_SOURCE", matrixMaid, 2, 2);
        check(
            invoke("ACTUAL_SOURCE", x, Y, z, SOURCE, actual, new ItemStack(Items.stick, 9)),
            "API_ACTUAL_SOURCE ignores decoy argument and places actual source");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == hookBlock
                && world.getBlockMetadata(x, Y, z) == 5,
            "API_ACTUAL_SOURCE extracts one and preserves metadata/NBT");
        checkHookCount("API_ACTUAL_SOURCE", 5, 1.0F, true);

        x += 3;
        floor(x, Y, z);
        check(!invoke("EMPTY", x, Y, z, SOURCE, null, new ItemStack(hookItem)), "empty actual slot fails");
        check(count(matrixMaid, SOURCE) == 0 && world.isAirBlock(x, Y, z), "empty slot never uses supplied token");
        for (int amount = 0; amount >= -1; amount--) {
            ItemStack empty = token("API_NONPOSITIVE_" + amount, matrixMaid, 1, 4);
            empty.stackSize = amount;
            check(
                !invoke("NONPOSITIVE_" + amount, x, Y, z, SOURCE, empty, empty),
                "nonpositive source fails " + amount);
            check(
                count(matrixMaid, SOURCE) == amount && world.isAirBlock(x, Y, z),
                "nonpositive source unchanged " + amount);
        }
        for (int slot : new int[] { MaidInventory.HEAD, MaidInventory.SIZE - 1 }) {
            ItemStack excluded = token("API_EXCLUDED_" + slot, matrixMaid, 2, 4);
            require(slot < SOURCE || slot >= matrixMaid.getAvailableBackpackIndex(), "excluded slot premise " + slot);
            check(
                !invoke("EXCLUDED_" + slot, x, Y, z, slot, excluded, excluded),
                "excluded physical source fails " + slot);
            check(count(matrixMaid, slot) == 2 && world.isAirBlock(x, Y, z), "excluded source preserved " + slot);
        }
        check(!invoke("NEGATIVE_SLOT", x, Y, z, -1, null, new ItemStack(hookItem)), "negative physical source fails");

        x += 3;
        floor(x, Y, z);
        ItemStack nonBlock = new ItemStack(Items.stick, 2);
        check(!invoke("NON_BLOCK", x, Y, z, SOURCE, nonBlock, nonBlock), "non ItemBlock source fails");
        check(
            count(matrixMaid, SOURCE) == 1 && world.isAirBlock(x, Y, z),
            "non ItemBlock still pre-extracts one without refund");

        for (int height : new int[] { -1, 256 }) {
            ItemStack invalidHeight = token("API_HEIGHT_" + height, matrixMaid, 2, 4);
            check(
                !invoke("HEIGHT_" + height, x, height, z, SOURCE, invalidHeight, invalidHeight),
                "out-of-world height fails " + height);
            check(count(matrixMaid, SOURCE) == 1, "invalid height still consumes extracted one " + height);
        }

        x += 3;
        floor(x, Y, z);
        world.setBlock(x, Y, z, Blocks.tallgrass, 1, 3);
        require(
            world.getBlock(x, Y, z) == Blocks.tallgrass && Blocks.tallgrass.isReplaceable(world, x, Y, z),
            "replaceable matrix premise");
        actual = token("API_REPLACEABLE", matrixMaid, 2, 4);
        check(invoke("REPLACEABLE", x, Y, z, SOURCE, actual, actual), "replaceable target places in original cell");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == hookBlock && world.isAirBlock(x, Y + 1, z),
            "replaceable target has no UP shift");
        checkHookCount("API_REPLACEABLE", 7, 1.0F, true);

        x += 3;
        floor(x, Y, z);
        world.setBlock(x, Y, z, Blocks.stone);
        require(!Blocks.stone.isReplaceable(world, x, Y, z), "UP shift solid clicked-cell premise");
        actual = token("API_SHIFT", matrixMaid, 2, 4);
        check(invoke("SHIFT", x, Y, z, SOURCE, actual, actual), "occupied target shifts UP once");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == Blocks.stone
                && world.getBlock(x, Y + 1, z) == hookBlock,
            "UP shift preserves original cell");
        checkHookCount("API_SHIFT", 7, 0.0F, true);

        x += 3;
        floor(x, Y, z);
        world.setBlock(x, Y, z, Blocks.stone);
        world.setBlock(x, Y + 1, z, Blocks.stone);
        require(
            world.getBlock(x, Y, z) == Blocks.stone && world.getBlock(x, Y + 1, z) == Blocks.stone,
            "both candidate placement cells truly occupied");
        actual = token("API_OCCUPIED", matrixMaid, 2, 4);
        check(!invoke("OCCUPIED", x, Y, z, SOURCE, actual, actual), "two occupied cells fail");
        check(
            count(matrixMaid, SOURCE) == 1 && calls("API_OCCUPIED").isEmpty()
                && world.getBlock(x, Y + 1, z) == Blocks.stone,
            "occupied failure consumes one before placement checks");

        x += 3;
        floor(x, Y, z);
        EntityCow collision = new EntityCow(world);
        collision.setPosition(x + 0.5D, Y, z + 0.5D);
        collision.forceSpawn = true;
        require(world.spawnEntityInWorld(collision), "spawn actual placement collision entity");
        require(
            !world.checkNoEntityCollision(hookBlock.getCollisionBoundingBoxFromPool(world, x, Y, z)),
            "real target collision premise");
        actual = token("API_COLLISION", matrixMaid, 2, 4);
        check(!invoke("COLLISION", x, Y, z, SOURCE, actual, actual), "entity collision prevents placement");
        check(
            count(matrixMaid, SOURCE) == 1 && world.isAirBlock(x, Y, z) && calls("API_COLLISION").isEmpty(),
            "collision fails after one extraction and before dynamic hook");
        collision.setDead();

        x += 3;
        floor(x, Y, z);
        actual = token("API_HOOK_FALSE", matrixMaid, 2, 4);
        actual.getTagCompound()
            .setBoolean("Fail", true);
        check(!invoke("HOOK_FALSE", x, Y, z, SOURCE, actual, actual), "dynamic false hook is false");
        check(count(matrixMaid, SOURCE) == 1 && world.isAirBlock(x, Y, z), "hook false never refunds extracted one");
        checkHookCount("API_HOOK_FALSE", 7, 1.0F, false);

        x += 3;
        floor(x, Y, z);
        actual = token("API_HOOK_TRUE_CHANGED", matrixMaid, 2, 4);
        actual.getTagCompound()
            .setBoolean("ChangeAfter", true);
        check(
            invoke("HOOK_TRUE_CHANGED", x, Y, z, SOURCE, actual, actual),
            "dynamic true survives post-hook block replacement");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == Blocks.glass,
            "true hook outcome is not rejudged from final block identity");
        checkHookCount("API_HOOK_TRUE_CHANGED", 7, 1.0F, true);

        x += 3;
        floor(x, Y, z);
        actual = token("API_HOOK_CLEAR_COUNT", matrixMaid, 2, 4);
        actual.getTagCompound()
            .setBoolean("ClearCount", true);
        check(
            invoke("HOOK_CLEAR_COUNT", x, Y, z, SOURCE, actual, actual),
            "dynamic true still succeeds when hook consumes its one-item copy");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == hookBlock,
            "cleared hook copy decrements source exactly once");
        List<HookCall> clearedHooks = calls("API_HOOK_CLEAR_COUNT");
        check(
            clearedHooks.size() == 1 && clearedHooks.get(0).extractedStack != null
                && clearedHooks.get(0).extractedStack.stackSize == 0,
            "hook really clears extracted copy to zero");
        checkHookCount("API_HOOK_CLEAR_COUNT", 7, 1.0F, true);

        x += 3;
        floor(x, Y, z);
        world.setBlock(x, Y, z, Blocks.stone_slab, 0, 3);
        require(
            world.getBlock(x, Y, z) == Blocks.stone_slab && world.getBlockMetadata(x, Y, z) == 0,
            "actual lower slab for native merge");
        actual = new ItemStack(Item.getItemFromBlock(Blocks.stone_slab), 2, 0);
        check(invoke("SLAB_MERGE", x, Y, z, SOURCE, actual, actual), "native slab merges in clicked cell");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == Blocks.double_stone_slab
                && world.isAirBlock(x, Y + 1, z),
            "native slab merge preserves exact source count");

        x += 3;
        floor(x, Y, z);
        world.setBlock(x, Y, z, Blocks.stone_slab, 0, 3);
        world.setBlock(x, Y + 1, z, Blocks.stone);
        world.setBlock(x, Y + 2, z, Blocks.stone);
        require(
            world.getBlock(x, Y, z) == Blocks.stone_slab && world.getBlockMetadata(x, Y, z) == 0
                && world.getBlock(x, Y + 1, z) == Blocks.stone
                && world.getBlock(x, Y + 2, z) == Blocks.stone,
            "slab merge collision target and both fallback cells are occupied");
        EntityCow slabCollision = new EntityCow(world);
        slabCollision.setPosition(x + 0.5D, Y, z + 0.5D);
        slabCollision.forceSpawn = true;
        require(world.spawnEntityInWorld(slabCollision), "spawn slab merge collision entity");
        require(
            !world.checkNoEntityCollision(Blocks.double_stone_slab.getCollisionBoundingBoxFromPool(world, x, Y, z)),
            "real entity intersects the double-slab collision shape used by ItemSlab merge");
        actual = new ItemStack(Item.getItemFromBlock(Blocks.stone_slab), 2, 0);
        check(
            !invoke("SLAB_COLLISION", x, Y, z, SOURCE, actual, actual),
            "slab collision cannot report unconsumed native merge as success");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == Blocks.stone_slab
                && world.getBlockMetadata(x, Y, z) == 0
                && world.getBlock(x, Y + 1, z) == Blocks.stone
                && world.getBlock(x, Y + 2, z) == Blocks.stone
                && calls("API_SLAB_COLLISION").isEmpty(),
            "slab collision extracts one without merge or neighboring fallback placement");
        slabCollision.setDead();

        x += 3;
        floor(x, Y, z);
        world.setBlock(x, Y, z, Blocks.snow_layer, 1, 3);
        require(
            world.getBlock(x, Y, z) == Blocks.snow_layer && world.getBlockMetadata(x, Y, z) == 1,
            "actual snow layers for native stacking");
        actual = new ItemStack(Item.getItemFromBlock(Blocks.snow_layer), 2, 0);
        check(invoke("SNOW_STACK", x, Y, z, SOURCE, actual, actual), "native snow stacks in clicked cell");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == Blocks.snow_layer
                && world.getBlockMetadata(x, Y, z) == 2,
            "native snow stack increments metadata once");

        x += 3;
        floor(x, Y, z);
        world.setBlock(x, Y, z, Blocks.snow_layer, 1, 3);
        world.setBlock(x, Y + 1, z, Blocks.stone);
        world.setBlock(x, Y + 2, z, Blocks.stone);
        require(
            world.getBlock(x, Y, z) == Blocks.snow_layer && world.getBlockMetadata(x, Y, z) == 1
                && world.getBlock(x, Y + 1, z) == Blocks.stone
                && world.getBlock(x, Y + 2, z) == Blocks.stone,
            "snow stack target and both fallback cells are occupied");
        EntityCow snowCollision = new EntityCow(world);
        snowCollision.setPosition(x + 0.5D, Y, z + 0.5D);
        snowCollision.forceSpawn = true;
        require(world.spawnEntityInWorld(snowCollision), "spawn snow stacking collision entity");
        Blocks.snow_layer.setBlockBoundsBasedOnState(world, x, Y, z);
        require(
            !world.checkNoEntityCollision(Blocks.snow_layer.getCollisionBoundingBoxFromPool(world, x, Y, z)),
            "real entity intersects current snow layer collision shape");
        actual = new ItemStack(Item.getItemFromBlock(Blocks.snow_layer), 2, 0);
        check(
            !invoke("SNOW_COLLISION", x, Y, z, SOURCE, actual, actual),
            "snow collision cannot report unconsumed native stack as success");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == Blocks.snow_layer
                && world.getBlockMetadata(x, Y, z) == 1
                && world.getBlock(x, Y + 1, z) == Blocks.stone
                && world.getBlock(x, Y + 2, z) == Blocks.stone
                && calls("API_SNOW_COLLISION").isEmpty(),
            "snow collision extracts one without stacking or neighboring fallback placement");
        snowCollision.setDead();

        x += 3;
        floor(x, Y, z);
        actual = new ItemStack(Item.getItemFromBlock(Blocks.chest), 2, 0);
        actual.setStackDisplayName("default-placement-name");
        check(
            invoke("CHEST_ACTOR", x, Y, z, SOURCE, actual, actual),
            "player-dependent chest callback does not receive null");
        check(
            count(matrixMaid, SOURCE) == 1 && world.getBlock(x, Y, z) == Blocks.chest
                && world.getBlockMetadata(x, Y, z) == 3,
            "chest uses fixed NORTH actor's placement orientation");
        TileEntityChest chest = (TileEntityChest) world.getTileEntity(x, Y, z);
        require(chest != null, "placed chest creates its real tile entity");
        check(
            "default-placement-name".equals(chest.getInventoryName()),
            "custom chest name survives the extracted stack into its tile entity");

        int predicateX = 90;
        floor(predicateX, Y, z);
        world.setBlock(predicateX, Y - 1, z, ModBlocks.SNACK_CABINET);
        world.setBlock(predicateX, Y, z, Blocks.tallgrass, 1, 3);
        require(world.getBlock(predicateX, Y, z) == Blocks.tallgrass, "predicate replaceable block is present");
        check(
            edible.shouldPlaceTo(matrixMaid, predicateX, Y, z, new ItemStack(hookItem)),
            "default predicate permits replaceable cell above snack stand");
        world.setBlock(predicateX, Y - 1, z, Blocks.stone);
        check(
            !edible.shouldPlaceTo(matrixMaid, predicateX, Y, z, new ItemStack(hookItem)),
            "default predicate still requires snack stand");
        int footX = MathHelper.floor_double(matrixMaid.posX);
        int footZ = MathHelper.floor_double(matrixMaid.posZ);
        world.setBlock(footX, Y - 1, footZ, ModBlocks.SNACK_CABINET);
        require(world.isAirBlock(footX, Y, footZ), "predicate maid-foot cell is empty");
        check(
            !edible.shouldPlaceTo(matrixMaid, footX, Y, footZ, new ItemStack(hookItem)),
            "default predicate excludes maid foot position");
        record("API_PREDICATE replaceable=true missingStand=false footExcluded=true");
    }

    private void checkHookCount(String name, int metadata, float hitY, boolean placedBy) {
        List<HookCall> found = calls(name);
        check(found.size() == 1, name + " exactly one dynamic placeBlockAt invocation");
        if (!found.isEmpty()) validateHook(found.get(0), name, metadata, hitY, placedBy);
    }

    /** This registered implementation intentionally inherits both default placement methods. */
    private static final class DefaultEdible implements IMaidEdibleBlock {

        @Override
        public boolean shouldMoveTo(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            return false;
        }

        @Override
        public int getFavorabilityPoints(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            return 1;
        }

        @Override
        public boolean consume(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            return false;
        }

        @Override
        public boolean canPlaceAsFood(EntityMaid maid, ItemStack stack, int slotIndex) {
            return stack != null && stack.stackSize > 0 && stack.getItem() == hookItem;
        }
    }

    public static final class HookItem extends ItemBlock {

        private int metadataInput;

        public HookItem(Block block) {
            super(block);
            setHasSubtypes(true);
        }

        @Override
        public int getMetadata(int damage) {
            metadataInput = damage + 1;
            return metadataInput;
        }

        @Override
        public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World targetWorld, int x, int y, int z,
            int side, float hitX, float hitY, float hitZ, int metadata) {
            NBTTagCompound tag = stack.getTagCompound();
            HookCall call = new HookCall(tag == null ? "missing" : tag.getString("Proof"), x, y, z);
            call.maidUuid = tag == null ? "missing" : tag.getString("Maid");
            call.count = stack.stackSize;
            call.extractedStack = stack;
            call.metadata = metadata;
            call.shapeMetadata = hookBlock.shapeMetadata;
            call.side = side;
            call.hitX = hitX;
            call.hitY = hitY;
            call.hitZ = hitZ;
            call.actor = player;
            call.actorYaw = player == null ? Float.NaN : player.rotationYaw;
            call.tick = instance.elapsed();
            instance.hooks.add(call);
            instance.currentHook = call;
            instance.check(
                metadataInput == stack.getItemDamage() + 1,
                call.proof + " dynamic getMetadata used original damage");
            boolean result = tag != null && tag.getBoolean("Fail") ? false
                : super.placeBlockAt(stack, player, targetWorld, x, y, z, side, hitX, hitY, hitZ, metadata);
            if (result && tag != null && tag.getBoolean("ClearCount")) stack.stackSize = 0;
            if (result && tag != null && tag.getBoolean("ChangeAfter")) {
                require(targetWorld.setBlock(x, y, z, Blocks.glass), "dynamic hook intentionally changes final block");
            }
            instance.currentHook = null;
            instance.record(
                "HOOK proof=" + call.proof
                    + " count="
                    + call.count
                    + " metadata="
                    + metadata
                    + " side="
                    + side
                    + " hitY="
                    + hitY
                    + " result="
                    + result
                    + " tick="
                    + call.tick);
            return result;
        }
    }

    public static final class HookBlock extends Block {

        private int shapeMetadata;

        private HookBlock() {
            super(Material.rock);
            setBlockName("tlm_default_smoke.food");
            setBlockTextureName("minecraft:stone");
        }

        @Override
        public int onBlockPlaced(World targetWorld, int x, int y, int z, int side, float hitX, float hitY, float hitZ,
            int metadata) {
            shapeMetadata = metadata;
            return metadata + 2;
        }

        @Override
        public void onBlockPlacedBy(World targetWorld, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
            HookCall call = instance.currentHook;
            require(call != null, "custom block placed-by runs inside real dynamic ItemBlock hook");
            call.placedBy++;
            call.placedByProof = stack.hasTagCompound() ? stack.getTagCompound()
                .getString("Proof") : "missing";
        }
    }

    private static final class HookCall {

        private final String proof;
        private final int x;
        private final int y;
        private final int z;
        private String maidUuid;
        private String placedByProof;
        private int count;
        private int metadata;
        private int shapeMetadata;
        private int side;
        private float hitX;
        private float hitY;
        private float hitZ;
        private EntityPlayer actor;
        private ItemStack extractedStack;
        private float actorYaw;
        private int placedBy;
        private long tick;

        private HookCall(String proof, int x, int y, int z) {
            this.proof = proof;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final class Probe {

        private final String name;
        private final EntityMaid maid;
        private final int startX;
        private final int targetX;
        private final int slot;
        private final int[] initialCounts = new int[MaidInventory.SIZE];
        private EntityAIMaidEdible goal;
        private int startEntityTick;
        private boolean sawPath;
        private boolean walked;
        private boolean complete;

        private Probe(String name, EntityMaid maid, int startX, int targetX, int slot) {
            this.name = name;
            this.maid = maid;
            this.startX = startX;
            this.targetX = targetX;
            this.slot = slot;
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            serverTicks++;
            if (!setup) {
                if (serverTicks == 40) setup();
                return;
            }
            if (!actionStarted) {
                if (++setupTicks >= 25) startAction();
                return;
            }
            actionTicks++;
            boolean all = true;
            for (Probe probe : probes) {
                checkNative(probe);
                all &= probe.complete;
            }
            if (!violations.isEmpty() && elapsed() >= 60)
                throw new AssertionError("default placement violations=" + violations);
            if (all) {
                require(violations.isEmpty(), "all native and API matrix assertions passed");
                require(elapsed() == actionTicks, "actual world tick delta equals observed scenario ticks");
                for (Probe probe : probes) require(
                    probe.maid.ticksExisted - probe.startEntityTick == actionTicks,
                    probe.name + " actual entity ticks equal world ticks");
                record(
                    "WORLD_PASS worldTickDelta=" + elapsed()
                        + " actualEntityTicks=true nativeProbes=3 apiCases="
                        + matrixCases);
                finish(null);
                return;
            }
            require(elapsed() < 180, "native inherited default probes finish without another 900 tick search");
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void check(boolean condition, String label) {
        if (!condition && !violations.contains(label)) {
            violations.add(label);
            record("VIOLATION " + label);
        }
    }

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_EDIBLE_DEFAULT " + line);
    }

    private void finish(Throwable failure) {
        if (done) return;
        done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL tick=" + actionTicks + " " + failure);
            for (Probe probe : probes) record(
                probe.name + " FINAL hooks="
                    + calls(probe.name).size()
                    + " sawPath="
                    + probe.sawPath
                    + " walked="
                    + probe.walked
                    + " source="
                    + count(probe.maid, probe.slot));
        }
        try {
            for (Probe probe : probes) probe.maid.setDead();
            if (matrixMaid != null) matrixMaid.setDead();
            for (ForgeChunkManager.Ticket ticket : tickets) ForgeChunkManager.releaseTicket(ticket);
            if (failure == null)
                record("PASS inheritedPlaceAsFood=true nativeNavigation=true nativeProbes=3 apiCases=" + matrixCases);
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
