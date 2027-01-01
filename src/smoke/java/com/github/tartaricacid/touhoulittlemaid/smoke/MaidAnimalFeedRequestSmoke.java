package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidRequestItemEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFeedAnimal;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFeedAnimal;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real animal breeding, food transfer/conservation and native paths; explicit arrival boundary. */
@Mod(
    modid = "tlm_animal_feed_request_smoke",
    name = "Maid animal feed request smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidAnimalFeedRequestSmoke {

    private static final String FEED_TASK_ID = "touhou_little_maid:feed_animal";
    private static final int X = 8, Y = 80, Z = 8;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private EntityCow cow;
    private EntityAIBase goal;
    private int ticks, cases, requests, externalFood, supplySlot;
    private boolean providerEnabled, reportOnly, done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (loaded, loadedWorld) -> {
                for (ForgeChunkManager.Ticket ticket : loaded) ForgeChunkManager.releaseTicket(ticket);
            });
    }

    @SubscribeEvent
    public void request(MaidRequestItemEvent event) {
        if (event.getMaid() != this.maid) return;
        ++this.requests;
        require(event.getMaxCount() == -1, "unlimited native food request");
        require(
            event.getItemFilter()
                .test(new ItemStack(Items.wheat))
                && !event.getItemFilter()
                    .test(new ItemStack(Items.stick))
                && !event.getItemFilter()
                    .test(null),
            "actual null-safe food predicate");
        if (this.reportOnly) {
            event.setRequestedItem(new ItemStack(Items.wheat, 4));
            event.setCanceled(true);
        } else if (this.providerEnabled && this.externalFood > 0) {
            MaidInventory inventory = this.maid.getMaidInventory();
            require(inventory.getStackInSlot(this.supplySlot) == null, "transfer into actually empty slot");
            require(
                this.supplySlot == MaidInventory.MAIN_HAND || this.supplySlot == MaidInventory.OFF_HAND
                    || this.supplySlot >= MaidInventory.EQUIPMENT_SLOTS
                        && this.supplySlot < inventory.getAvailableMaxIndex(),
                "available provider destination");
            ItemStack supplied = new ItemStack(Items.wheat, this.externalFood);
            inventory.setInventorySlotContents(this.supplySlot, supplied);
            event.setRequestedItem(supplied.copy());
            this.externalFood = 0;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            setup();
            runCase("empty_inventory_requests_then_feeds", this::initialSupply);
            runCase("lost_in_transit_arrival_resupply", () -> arrival(true));
            runCase("lost_in_transit_no_provider_noop", () -> arrival(false));
            runCase("action_prefers_backpack_over_hands", this::backpackFirst);
            runCase("missing_provider_respects_cooldown", this::missingProvider);
            runCase("reported_without_transfer_rejected", this::reportedOnly);
            runCase("ui_condition_remains_read_only", this::readOnlyCondition);
            runCase("animal_not_ready_at_work_is_rejected", this::changedAnimal);
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(
                this.cases == 8 && this.failures.isEmpty(),
                "complete animal feed request matrix: " + this.failures);
            System.out.println(
                "MAID_ANIMAL_FEED_REQUEST_PASS cases=8 actualAnimal=true foodConservation=true naturalTravel=false");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void setup() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        this.world.setWorldTime(1000L);
        // World entity paths use followRange+16 around floor(posY+1); XYZ paths followRange+8.
        // 121 loaded chunks cover both complete search boxes; each ticket holds at most 24.
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        for (int cx = -5; cx <= 5; cx++) for (int cz = -5; cz <= 5; cz++) {
            if (held == 24) {
                ticket = ForgeChunkManager.requestTicket(this, this.world, ForgeChunkManager.Type.NORMAL);
                require(ticket != null, "allocate native search-area ticket");
                this.tickets.add(ticket);
                held = 0;
            }
            this.world.theChunkProviderServer.loadChunk(cx, cz);
            ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(cx, cz));
            ++held;
        }
        require(MaidTaskManager.get(FEED_TASK_ID) instanceof TaskFeedAnimal, "registered production animal feed task");
        record(
            "START label=" + System.getProperty("tlm.animal.feed.request.case", "fixed")
                + " java="
                + System.getProperty("java.version")
                + " directGoal=true controlledBrainSnapshot=true naturalTravel=false");
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            this.requests = 0;
            this.externalFood = 0;
            this.providerEnabled = true;
            this.reportOnly = false;
            this.supplySlot = MaidInventory.EQUIPMENT_SLOTS;
            for (int x = 4; x <= 20; x++) for (int z = 4; z <= 12; z++) {
                this.world.setBlock(x, Y - 1, z, Blocks.stone);
                for (int y = Y; y <= Y + 3; y++) this.world.setBlockToAir(x, y, z);
            }
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X + 0.5D, Y, Z + 0.5D);
            this.maid.setTamed(true);
            this.maid.setPickupEnabled(false);
            this.maid.setMaidBackpackId("small_backpack");
            this.maid.onGround = true;
            this.maid.setSchedulePoint("work", X, Y, Z);
            this.maid.setSchedulePoint("idle", X, Y, Z);
            this.maid.setSchedulePoint("rest", X, Y, Z);
            this.maid.setScheduleDimension(0);
            this.maid.setScheduleConfigured(true);
            this.maid.setHomeMode(true);
            require(this.maid.isHomeMode() && this.maid.hasHome(), "actual home restriction");
            require(this.maid.setTask(FEED_TASK_ID), "select registered animal feed task");
            this.maid.forceSpawn = true;
            require(this.world.spawnEntityInWorld(this.maid), "spawn actual maid");
            this.cow = new EntityCow(this.world);
            this.cow.setPosition(X + 2.1D, Y, Z + 0.1D);
            this.cow.setGrowingAge(0);
            this.cow.forceSpawn = true;
            require(this.world.spawnEntityInWorld(this.cow), "spawn actual adult cow");
            this.maid.getBrain()
                .setMemory(MaidBrain.NEARBY_LIVING, Collections.<EntityLivingBase>singletonList(this.cow));
            this.goal = MaidTaskManager.get(FEED_TASK_ID)
                .createTask(this.maid);
            require(this.goal instanceof EntityAIMaidFeedAnimal, "production goal from registered task");
            nativePath();
            scenario.run();
            record("CASE_PASS " + name);
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            record("CASE_FAIL " + name + " " + failure);
            failure.printStackTrace();
        } finally {
            if (this.goal != null) this.goal.resetTask();
            this.goal = null;
            if (this.maid != null) this.world.removePlayerEntityDangerously(this.maid);
            if (this.cow != null) this.world.removePlayerEntityDangerously(this.cow);
            this.maid = null;
            this.cow = null;
        }
    }

    private void nativePath() {
        checkSearchChunks();
        require(
            this.cow.isEntityAlive() && !this.cow.isChild()
                && this.maid.isWithinHome(this.cow)
                && this.maid.getEntitySenses()
                    .canSee(this.cow),
            "actual visible adult cow");
        int x = MathHelper.floor_double(this.cow.posX);
        int y = MathHelper.floor_double(this.cow.boundingBox.minY);
        int z = MathHelper.floor_double(this.cow.posZ);
        PathEntity path = this.maid.getNavigator()
            .getPathToXYZ(x, y, z);
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        require(
            end != null && end.xCoord == x && end.yCoord == y && end.zCoord == z,
            "complete native cow target-cell path");
        record("PRECONDITION nativePathLength=" + path.getCurrentPathLength() + " cow=" + x + "," + y + "," + z);
    }

    private void checkSearchChunks() {
        int x = MathHelper.floor_double(this.maid.posX);
        int y = MathHelper.floor_double(this.maid.posY + 1.0D);
        int z = MathHelper.floor_double(this.maid.posZ);
        int reach = (int) (this.maid.getNavigator()
            .getPathSearchRange() + 16.0F);
        require(
            this.world.checkChunksExist(x - reach, y - reach, z - reach, x + reach, y + reach, z + reach),
            "complete Hodgepodge entity/XYZ search boxes");
    }

    private void initialSupply() {
        this.externalFood = 4;
        require(this.goal.shouldExecute(), "empty maid requests food and selects actual cow");
        require(this.requests == 1 && this.externalFood == 0, "one real startup food transfer");
        this.goal.startExecuting();
        require(this.goal.continueExecuting(), "actual breeding target remains valid");
        this.goal.updateTask();
        foodResult(3, 1, 4);
        require(this.requests == 1 && this.maid.isSwingInProgress, "supplied food is used without extra request");
    }

    private void arrival(boolean provide) {
        this.cow.setPosition(X + 6.1D, Y, Z + 0.1D);
        nativePath();
        this.externalFood = 4;
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.wheat));
        require(this.goal.shouldExecute(), "local food selects distant animal");
        this.goal.startExecuting();
        require(
            this.maid.getNavigator()
                .getPath() != null,
            "actual native feeding route starts");
        require(this.requests == 0, "local food avoids startup request");
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        ++this.externalFood;
        this.providerEnabled = false;
        for (int i = 0; i < 12; i++) {
            require(this.goal.continueExecuting(), "route survives temporarily absent food");
            this.goal.updateTask();
        }
        require(this.requests == 0 && !this.cow.isInLove(), "travel phase neither requests nor feeds");
        // Explicit arrival: the real path is not a natural-walking or scheduler acceptance claim.
        this.maid.setPosition(this.cow.posX - 1.0D, Y, this.cow.posZ);
        checkSearchChunks();
        this.providerEnabled = provide;
        this.supplySlot = MaidInventory.OFF_HAND;
        require(this.goal.continueExecuting(), "arrival keeps actual animal target");
        this.goal.updateTask();
        require(this.requests == 1, "arrival makes exactly one food request");
        require(!this.goal.continueExecuting(), "arrival action ends after supply success or failure");
        if (provide) {
            foodResult(4, 1, 5);
            require(
                this.maid.isSwingInProgress && this.maid.getSwingingHand() == MaidInventory.OFF_HAND,
                "actual offhand supply is consumed and swung");
        } else {
            foodResult(0, 0, 5);
            require(this.externalFood == 5 && !this.maid.isSwingInProgress, "missing provider cannot consume or feed");
        }
    }

    private void backpackFirst() {
        MaidInventory inventory = this.maid.getMaidInventory();
        inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.wheat, 2));
        inventory.setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.wheat, 4));
        inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(Items.wheat, 3));
        require(this.goal.shouldExecute(), "mixed available food selects animal");
        this.goal.startExecuting();
        this.goal.updateTask();
        require(
            inventory.getStackInSlot(MaidInventory.MAIN_HAND).stackSize == 2
                && inventory.getStackInSlot(MaidInventory.OFF_HAND).stackSize == 4
                && inventory.getStackInSlot(MaidInventory.EQUIPMENT_SLOTS).stackSize == 2,
            "real feed consumes backpack before both hands");
        foodResult(8, 1, 9);
        require(this.requests == 0, "existing food does not request external supply");
    }

    private void missingProvider() {
        require(!this.goal.shouldExecute(), "absent local/external food refuses startup");
        require(this.requests == 1, "initial scan asks external provider");
        for (int i = 0; i < 10; i++)
            require(!this.goal.shouldExecute(), "existing 12-23-check cooldown remains active");
        require(this.requests == 1 && !this.maid.isSwingInProgress, "cooldown does not repeatedly request food");
        foodResult(0, 0, 0);
    }

    private void reportedOnly() {
        this.reportOnly = true;
        require(!this.goal.shouldExecute(), "reported food without real transfer cannot enable work");
        require(this.requests == 1 && !this.maid.isSwingInProgress, "reported-only request is rejected");
        foodResult(0, 0, 0);
    }

    private void readOnlyCondition() {
        this.externalFood = 4;
        for (int i = 0; i < 12; i++) require(
            MaidTaskManager.get(FEED_TASK_ID)
                .getConditions(this.maid)
                .get(0)
                .met(),
            "upstream task UI can_feed condition is unconditional");
        require(this.requests == 0 && this.externalFood == 4, "UI condition never requests or transfers food");
        foodResult(0, 0, 4);
    }

    private void changedAnimal() {
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.wheat, 3));
        require(this.goal.shouldExecute(), "initial ready animal is selected");
        this.goal.startExecuting();
        this.cow.setGrowingAge(-24000);
        this.goal.updateTask();
        foodResult(3, 0, 3);
        require(
            this.requests == 0 && !this.maid.isSwingInProgress && !this.goal.continueExecuting(),
            "work-time state recheck rejects juvenile target without food cost or request");
    }

    private int foodCount() {
        int total = 0;
        MaidInventory inventory = this.maid.getMaidInventory();
        for (int slot = 0; slot < inventory.getAvailableMaxIndex(); slot++) {
            if (slot >= MaidInventory.HEAD && slot < MaidInventory.EQUIPMENT_SLOTS) continue;
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == Items.wheat) total += stack.stackSize;
        }
        return total;
    }

    private void foodResult(int availableFood, int consumedFood, int totalFood) {
        require(foodCount() == availableFood, "actual available food count");
        require(foodCount() + this.externalFood + consumedFood == totalFood, "local plus external food conservation");
        require(this.cow.isEntityAlive() && this.cow.isInLove() == (consumedFood > 0), "real animal breeding state");
        record(
            "FOOD local=" + availableFood
                + " external="
                + this.externalFood
                + " consumed="
                + consumedFood
                + " total="
                + totalFood
                + " requests="
                + this.requests
                + " love="
                + this.cow.isInLove());
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_ANIMAL_FEED_REQUEST " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        if (failure != null) failure.printStackTrace();
        try {
            record(failure == null ? "PASS" : "FAIL " + failure);
            for (ForgeChunkManager.Ticket ticket : this.tickets) ForgeChunkManager.releaseTicket(ticket);
            this.tickets.clear();
            Files.write(Paths.get("observations.txt"), this.observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable outputFailure) {
            outputFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private interface Scenario {

        void run() throws Exception;
    }
}
