package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidRequestItemEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidPlaceTorch;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskTorch;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Actual torch requests, native target paths and real placement/inventory behavior. */
@Mod(
    modid = "tlm_torch_request_smoke",
    name = "Maid torch request smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidTorchRequestSmoke {

    private static final int X = 8, Y = 80, Z = 8;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private EntityAIBase goal;
    private int ticks, cases, requests, externalTorches, supplySlot;
    private boolean reportOnly;
    private boolean done;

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
        require(event.getMaxCount() == -1, "native torch request has no arbitrary quantity cap");
        require(
            event.getItemFilter()
                .test(new ItemStack(Blocks.torch)),
            "provider sees actual torch predicate");
        require(
            !event.getItemFilter()
                .test(new ItemStack(Items.stick))
                && !event.getItemFilter()
                    .test(null),
            "provider predicate excludes wrong and null items");
        if (this.reportOnly) {
            event.setRequestedItem(new ItemStack(Blocks.torch, 4));
            event.setCanceled(true);
        } else if (this.externalTorches > 0) {
            require(
                this.maid.getMaidInventory()
                    .getStackInSlot(this.supplySlot) == null,
                "fixture transfers into an actually empty available slot");
            ItemStack supplied = new ItemStack(Blocks.torch, this.externalTorches);
            this.maid.getMaidInventory()
                .setInventorySlotContents(this.supplySlot, supplied);
            event.setRequestedItem(supplied.copy());
            this.externalTorches = 0;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            setup();
            runCase("empty_inventory_requests_then_places", this::initialSupply);
            runCase("missing_provider_respects_scan_cooldown", this::missingProvider);
            runCase("existing_inventory_needs_no_request", this::existingSupply);
            runCase("lost_in_transit_requests_only_on_arrival", () -> arrival(true));
            runCase("lost_in_transit_delayed_supply_resumes_target", () -> arrival(false));
            runCase("ui_condition_remains_read_only", this::readOnlyCondition);
            runCase("reported_supply_without_transfer_rejected", this::reportedOnly);
            runCase("backpack_torches_consumed_before_hands", this::backpackFirst);
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 8 && this.failures.isEmpty(), "complete torch request matrix: " + this.failures);
            System.out
                .println("MAID_TORCH_REQUEST_PASS cases=8 registeredTask=true nativePath=true naturalTravel=false");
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
        this.world.setWorldTime(18000L);
        this.world.skylightSubtracted = this.world.calculateSkylightSubtracted(1.0F);
        // Hodgepodge requires the entire follow-range+8 XYZ search box, even for a one-node path.
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        for (int cx = -4; cx <= 5; cx++) for (int cz = -4; cz <= 5; cz++) {
            if (held == 24) {
                ticket = ForgeChunkManager.requestTicket(this, this.world, ForgeChunkManager.Type.NORMAL);
                require(ticket != null, "allocate complete native search-area ticket");
                this.tickets.add(ticket);
                held = 0;
            }
            this.world.theChunkProviderServer.loadChunk(cx, cz);
            ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(cx, cz));
            ++held;
        }
        require(MaidTaskManager.get(TaskTorch.ID) instanceof TaskTorch, "registered production torch task");
        record(
            "START label=" + System.getProperty("tlm.torch.request.case", "fixed")
                + " java="
                + System.getProperty("java.version")
                + " directGoal=true naturalTravel=false");
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            this.requests = 0;
            this.externalTorches = 0;
            this.supplySlot = MaidInventory.EQUIPMENT_SLOTS;
            this.reportOnly = false;
            for (int x = 4; x <= 18; x++) for (int z = 4; z <= 12; z++) {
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
            require(this.maid.isHomeMode() && this.maid.hasHome(), "actual home-mode restriction");
            require(this.maid.setTask(TaskTorch.ID), "select registered torch task");
            this.maid.forceSpawn = true;
            require(this.world.spawnEntityInWorld(this.maid), "spawn actual maid");
            this.goal = MaidTaskManager.get(TaskTorch.ID)
                .createTask(this.maid);
            require(this.goal instanceof EntityAIMaidPlaceTorch, "actual registered production goal");
            require(
                this.world.getBlockLightValue_do(X, Y, Z, false) < 9,
                "native night light is below torch threshold");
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
            this.maid = null;
        }
    }

    private void nativePath() {
        PathEntity path = this.maid.getNavigator()
            .getPathToXYZ(X + 0.5D, Y, Z + 0.5D);
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        require(
            end != null && end.xCoord == X && end.yCoord == Y && end.zCoord == Z,
            "fixture supplies real complete native target-cell path");
        record("PRECONDITION nativePathLength=" + path.getCurrentPathLength() + " maidX=" + this.maid.posX);
    }

    private void initialSupply() {
        this.externalTorches = 4;
        require(this.goal.shouldExecute(), "empty maid requests supply and selects native dark plot");
        require(this.requests == 1 && this.externalTorches == 0, "exactly one external transfer at scan boundary");
        place(3, MaidInventory.EQUIPMENT_SLOTS);
        require(this.requests == 1, "existing supplied stack causes no additional request");
    }

    private void missingProvider() {
        require(!this.goal.shouldExecute(), "empty provider cannot start torch work");
        require(this.requests == 1, "scan boundary still emits request without provider");
        for (int i = 0; i < 20; i++) require(!this.goal.shouldExecute(), "scan cooldown remains active");
        require(
            this.requests == 1 && this.world.isAirBlock(X, Y, Z) && !this.maid.isSwingInProgress,
            "cooldown does not repeatedly request or place");
        this.externalTorches = 4;
        int elapsed = 0;
        do {
            this.maid.ticksExisted++;
            elapsed++;
        } while (!this.goal.shouldExecute() && elapsed < 241);
        require(elapsed >= 121 && elapsed <= 240, "resupply scan deadline");
        place(3, MaidInventory.EQUIPMENT_SLOTS);
        this.goal.resetTask();
        this.world.setBlockToAir(X, Y, Z);
        this.maid.ticksExisted += 5;
        require(!this.goal.shouldExecute(), "skip five ticks after selection");
        this.maid.ticksExisted++;
        require(this.goal.shouldExecute(), "rescan on sixth tick");
        place(2, MaidInventory.EQUIPMENT_SLOTS);
    }

    private void existingSupply() {
        this.externalTorches = 4;
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Blocks.torch, 3));
        require(this.goal.shouldExecute(), "existing torch selects native plot");
        place(2, MaidInventory.MAIN_HAND);
        require(this.requests == 0 && this.externalTorches == 4, "available inventory does not ask external provider");
    }

    private void arrival(boolean provide) {
        this.maid.setPosition(X + 5.5D, Y, Z + 0.5D);
        nativePath();
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Blocks.torch));
        require(this.goal.shouldExecute(), "existing torch selects remote native target");
        this.goal.startExecuting();
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        require(this.goal.continueExecuting(), "stock change does not discard pending native route");
        for (int i = 0; i < 12; i++) {
            this.goal.updateTask();
            require(this.goal.continueExecuting(), "pending route remains usable without per-tick supply checks");
        }
        require(this.requests == 0 && this.world.isAirBlock(X, Y, Z), "travel phase does not request or place");
        // Explicit arrival positioning isolates lifecycle behavior; this is not natural-travel acceptance.
        this.maid.setPosition(X + 0.5D, Y, Z + 0.5D);
        this.externalTorches = provide ? 4 : 0;
        this.supplySlot = MaidInventory.OFF_HAND;
        this.goal.updateTask();
        require(this.requests == 1, "arrival requests once before checking supply availability");
        if (!provide) {
            require(this.goal.continueExecuting(), "arrival supply failure retains the selected target");
            require(
                this.world.isAirBlock(X, Y, Z) && !this.maid.isSwingInProgress
                    && this.maid.getMaidInventory()
                        .findItem(stack -> stack.getItem() == Item.getItemFromBlock(Blocks.torch)) < 0,
                "arrival supply failure leaves world and inventory unchanged");
            this.externalTorches = 4;
            this.goal.updateTask();
            require(this.requests == 2, "retained target requests again when the provider becomes available");
        }
        require(!this.goal.continueExecuting(), "successful arrival placement completes the retained target");
        require(
            this.world.getBlock(X, Y, Z) == Blocks.torch && this.world.getBlockMetadata(X, Y, Z) == 5,
            "actual standing torch placed after immediate or delayed arrival supply");
        require(
            this.maid.getMaidInventory()
                .getStackInSlot(MaidInventory.OFF_HAND).stackSize == 3 && this.externalTorches == 0
                && this.maid.isSwingInProgress
                && this.maid.getSwingingHand() == MaidInventory.OFF_HAND,
            "arrival uses one supplied off-hand torch");
    }

    private void place(int remaining, int slot) {
        this.goal.startExecuting();
        require(this.goal.continueExecuting(), "actual selected plot remains valid");
        this.goal.updateTask();
        require(
            this.world.getBlock(X, Y, Z) == Blocks.torch && this.world.getBlockMetadata(X, Y, Z) == 5,
            "real standing torch placed on actual support");
        ItemStack stack = this.maid.getMaidInventory()
            .getStackInSlot(slot);
        require(stack != null && stack.stackSize == remaining, "exactly one torch consumed from original slot");
        require(
            this.maid.isSwingInProgress && this.maid.getSwingingHand()
                == (slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND),
            "correct work hand swings");
        require(!this.goal.continueExecuting(), "placement completes current goal action");
    }

    private void readOnlyCondition() {
        this.externalTorches = 4;
        for (int i = 0; i < 12; i++) require(
            !MaidTaskManager.get(TaskTorch.ID)
                .getConditions(this.maid)
                .get(0)
                .met(),
            "UI condition reflects actual absent supplies");
        require(this.requests == 0 && this.externalTorches == 4, "UI checks cannot transfer external supplies");
    }

    private void reportedOnly() {
        this.reportOnly = true;
        require(!this.goal.shouldExecute(), "reported item without actual transfer cannot start work");
        require(
            this.requests == 1 && this.world.isAirBlock(X, Y, Z) && !this.maid.isSwingInProgress,
            "rescan rejects provider report without usable stock");
    }

    private void backpackFirst() {
        MaidInventory inventory = this.maid.getMaidInventory();
        inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Blocks.torch, 5));
        inventory.setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Blocks.torch, 7));
        inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(Blocks.torch, 3));
        require(this.goal.shouldExecute(), "mixed supplies select actual native plot");
        place(2, MaidInventory.EQUIPMENT_SLOTS);
        require(
            inventory.getStackInSlot(MaidInventory.MAIN_HAND).stackSize == 5
                && inventory.getStackInSlot(MaidInventory.OFF_HAND).stackSize == 7
                && this.requests == 0,
            "upstream backpack-first work preserves both hand stacks without requesting supply");
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_TORCH_REQUEST " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        try {
            if (failure != null) {
                failure.printStackTrace();
                record("FAIL " + failure);
            }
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
