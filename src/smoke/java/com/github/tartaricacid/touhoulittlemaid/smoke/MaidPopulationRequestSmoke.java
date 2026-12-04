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
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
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

/** MIT. Real population-control targets, food qualification and attacks; explicit arrival boundary. */
@Mod(
    modid = "tlm_population_request_smoke",
    name = "Maid population request smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPopulationRequestSmoke {

    private static final String FEED_TASK_ID = "touhou_little_maid:feed_animal";
    private static final int X = 8, Y = 80, Z = 8;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private final List<EntityCow> candidates = new ArrayList<EntityCow>();
    private int originalLimit;
    private boolean limitChanged;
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
            runCase("external_food_qualifies_real_attack_without_consumption", this::externalSupply);
            runCase("existing_food_needs_no_request", this::existingSupply);
            runCase("missing_provider_retries_each_acquisition", this::missingProvider);
            runCase("running_attack_does_not_request_after_stock_removal", this::stockRemovedDuringRoute);
            runCase("reported_without_transfer_rejected", this::reportedOnly);
            runCase("weapon_population_and_age_gates_precede_requests", this::rejectionGates);
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 6 && this.failures.isEmpty(), "complete population request matrix: " + this.failures);
            System.out.println(
                "MAID_POPULATION_REQUEST_PASS cases=6 actualAttack=true foodNotConsumed=true naturalTravel=false");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void setup() {
        this.originalLimit = GeneralConfig.feedAnimalMaxNumber;
        this.limitChanged = true;
        GeneralConfig.feedAnimalMaxNumber = 6;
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
            "START label=" + System.getProperty("tlm.population.request.case", "fixed")
                + " java="
                + System.getProperty("java.version")
                + " directGoal=true controlledBrainSnapshot=true naturalTravel=false populationConfig="
                + GeneralConfig.feedAnimalMaxNumber);
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            this.candidates.clear();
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
            this.maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.wooden_sword));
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
            this.cow = createCow(X + 2.1D, Z + 0.1D, 0);
            // The config's legal minimum is6, and culling starts at limit-2. Only one adult is eligible.
            createCow(X + 5.5D, Z - 1.5D, -24000);
            createCow(X + 5.5D, Z + 1.5D, -24000);
            createCow(X + 5.5D, Z + 3.5D, -24000);
            for (EntityCow candidate : this.candidates) {
                require(
                    candidate.isEntityAlive() && this.maid.isWithinHome(candidate)
                        && this.maid.getEntitySenses()
                            .canSee(candidate),
                    "all four counted animals really visible and within home");
            }
            restoreSnapshot();
            require(
                this.candidates.size() == GeneralConfig.feedAnimalMaxNumber - 2,
                "real population count reaches legal culling threshold");
            require(
                MaidTaskManager.get(FEED_TASK_ID)
                    .createWorkGoals(this.maid)
                    .size() == 2
                    && MaidTaskManager.get(FEED_TASK_ID)
                        .createWorkGoals(this.maid)
                        .get(1)
                        .priority() == 6,
                "registered feed task exposes priority6 population-control work goal");
            this.goal = MaidTaskManager.get(FEED_TASK_ID)
                .createWorkGoals(this.maid)
                .get(1)
                .goal();
            require(
                this.goal instanceof EntityAIMaidFeedAnimal,
                "population-control goal from actual registered work list");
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
            for (EntityCow candidate : this.candidates) this.world.removePlayerEntityDangerously(candidate);
            this.candidates.clear();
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

    private EntityCow createCow(double x, double z, int age) {
        EntityCow candidate = new EntityCow(this.world);
        candidate.setPosition(x, Y, z);
        candidate.setGrowingAge(age);
        candidate.forceSpawn = true;
        require(this.world.spawnEntityInWorld(candidate), "spawn actual counted cow");
        this.candidates.add(candidate);
        return candidate;
    }

    private void restoreSnapshot() {
        this.maid.getBrain()
            .setMemory(MaidBrain.NEARBY_LIVING, new ArrayList<EntityLivingBase>(this.candidates));
    }

    private void externalSupply() {
        this.externalFood = 4;
        require(this.goal.shouldExecute(), "external food makes actual adult eligible for culling");
        require(this.requests == 1 && this.externalFood == 0, "exactly one real food transfer at acquisition");
        attack();
        foodResult(4, 0, 4);
        require(this.requests == 1, "running attack does not request more food");
    }

    private void existingSupply() {
        this.externalFood = 4;
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.wheat, 3));
        require(this.goal.shouldExecute(), "available offhand food qualifies actual adult");
        attack();
        foodResult(3, 4, 7);
        require(this.requests == 0, "available food leaves external stock untouched");
    }

    private void attack() {
        float health = this.cow.getHealth();
        this.goal.startExecuting();
        require(
            this.maid.getAttackTarget() == this.cow && this.goal.continueExecuting(),
            "real population goal owns attack target");
        this.goal.updateTask();
        require(
            this.cow.getHealth() < health && this.cow.isEntityAlive() && !this.cow.isInLove(),
            "actual culling attack damages live cow without entering breeding state");
        require(
            this.maid.isSwingInProgress && this.maid.getHeldItem() != null
                && this.maid.getHeldItem()
                    .getItem() == Items.wooden_sword,
            "attack swings and preserves actual main-hand weapon");
    }

    private void missingProvider() {
        float health = this.cow.getHealth();
        for (int i = 0; i < 4; i++) {
            require(!this.goal.shouldExecute(), "no food provider means no eligible culling target");
            require(this.requests == i + 1, "every acquisition attempt may retry without invented cooldown");
        }
        require(
            this.cow.getHealth() == health && this.maid.getAttackTarget() == null && !this.maid.isSwingInProgress,
            "failed acquisition cannot attack");
        foodResult(0, 0, 0);
    }

    private void stockRemovedDuringRoute() {
        this.cow.setPosition(X + 6.1D, Y, Z + 0.1D);
        nativePath();
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(Items.wheat, 3));
        require(this.goal.shouldExecute(), "stocked culling selects actual distant target");
        this.goal.startExecuting();
        require(
            this.maid.getAttackTarget() == this.cow && this.maid.getNavigator()
                .getPath() != null,
            "real native population-control route starts");
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, null);
        this.externalFood = 3;
        this.providerEnabled = false;
        for (int i = 0; i < 12; i++) {
            require(this.goal.continueExecuting(), "running target does not depend on current food");
            this.goal.updateTask();
        }
        require(this.requests == 0 && !this.maid.isSwingInProgress, "travel has no food request or attack");
        // Explicit arrival positioning: native route is real; natural walking is not claimed.
        this.maid.setPosition(this.cow.posX - 1.0D, Y, this.cow.posZ);
        checkSearchChunks();
        float health = this.cow.getHealth();
        require(this.goal.continueExecuting(), "arrival retains actual attack target without food");
        this.goal.updateTask();
        require(
            this.cow.getHealth() < health && this.requests == 0 && this.maid.isSwingInProgress,
            "actual attack after food removal issues no food request");
        foodResult(0, 3, 3);
    }

    private void reportedOnly() {
        this.reportOnly = true;
        float health = this.cow.getHealth();
        require(!this.goal.shouldExecute(), "report without real inventory transfer cannot qualify culling");
        require(
            this.requests == 1 && this.cow.getHealth() == health
                && this.maid.getAttackTarget() == null
                && !this.maid.isSwingInProgress,
            "one reported-only request causes no attack");
        foodResult(0, 0, 0);
    }

    private void rejectionGates() {
        this.externalFood = 4;
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        require(!this.goal.shouldExecute() && this.requests == 0, "absent weapon rejects before requesting");
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.wooden_sword));
        this.maid.getBrain()
            .setMemory(MaidBrain.NEARBY_LIVING, Collections.<EntityLivingBase>singletonList(this.cow));
        require(
            !this.goal.shouldExecute() && this.requests == 0,
            "below legal population threshold rejects before requesting");
        restoreSnapshot();
        this.cow.setGrowingAge(-24000);
        require(!this.goal.shouldExecute() && this.requests == 0, "only juveniles cannot trigger food requests");
        require(
            this.maid.getAttackTarget() == null && !this.maid.isSwingInProgress,
            "all rejected starts leave no target or work");
        foodResult(0, 4, 4);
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

    private void foodResult(int local, int external, int total) {
        require(
            foodCount() == local && this.externalFood == external && local + external == total,
            "culling leaves local plus external food conserved without consumption");
        require(this.cow.isEntityAlive() && !this.cow.isInLove(), "culling never breeds actual cow");
        record(
            "FOOD local=" + local
                + " external="
                + external
                + " consumed=0 total="
                + total
                + " requests="
                + this.requests
                + " health="
                + this.cow.getHealth());
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_POPULATION_REQUEST " + line);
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
            if (this.limitChanged) GeneralConfig.feedAnimalMaxNumber = this.originalLimit;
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
