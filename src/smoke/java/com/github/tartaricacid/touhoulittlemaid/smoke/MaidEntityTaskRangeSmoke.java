package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFeedAnimal;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityMaidArrow;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskBowAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskDanmakuAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskExtinguishing;
import com.github.tartaricacid.touhoulittlemaid.task.TaskMilk;
import com.github.tartaricacid.touhoulittlemaid.task.TaskShears;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Production goals, actual Brain sensing and native WorldServer routes; no synthetic nearby memory. */
@Mod(
    modid = "tlm_entity_task_range_smoke",
    name = "Maid entity task range smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidEntityTaskRangeSmoke {

    private static final double X = 32.5D, Y = 80.0D, Z = 32.5D;
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private EntityLivingBase target;
    private EntityAIBase goal;
    private EntityPlayer owner;
    private int ticks;
    private int cases;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (loaded, loadedWorld) -> {
                for (ForgeChunkManager.Ticket ticket : loaded) ForgeChunkManager.releaseTicket(ticket);
            });
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        int previousWork = GeneralConfig.maidWorkRange;
        int previousNonHome = GeneralConfig.maidNonHomeRange;
        int previousAnimalLimit = GeneralConfig.feedAnimalMaxNumber;
        try {
            setup();
            for (String kind : new String[] { "attack", "milk", "shears", "feed" }) {
                check(kind, "home32_distance30", 32, true, 30, true);
                check(kind, "home64_distance63", 64, true, 63, true);
                check(kind, "home8_rejects10", 8, true, 10, false);
                check(kind, "home64_excludes_exact_boundary", 64, true, 64, false);
                check(kind, "nonhome32_distance30", 32, false, 30, true);
                check(kind, "nonhome8_rejects10", 8, false, 10, false);
                checkContinuation(kind, true);
                if (!"attack".equals(kind)) checkContinuation(kind, false);
            }
            checkOwnerRange(false);
            checkOwnerRange(true);
            checkOwnerlessAttackRange();
            checkHomeMeleeDistance();
            checkRidingAttack();
            checkCullingRange();
            checkShotConditions();
            System.out.println(
                "MAID_ENTITY_TASK_RANGE_PASS cases=" + this.cases
                    + " actualBrain=true nativePaths=true productionGoals=true naturalTravel=false");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_ENTITY_TASK_RANGE_FAIL cases=" + this.cases + " " + failure);
            finish("FAIL");
        } finally {
            cleanup();
            GeneralConfig.maidWorkRange = previousWork;
            GeneralConfig.maidNonHomeRange = previousNonHome;
            GeneralConfig.feedAnimalMaxNumber = previousAnimalLimit;
        }
    }

    private void checkShotConditions() {
        fixture("attack", 16, false, 5, false, 0.0D);
        MaidInventory inventory = this.maid.getMaidInventory();
        TaskExtinguishing extinguish = new TaskExtinguishing();
        inventory.setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(ModItems.EXTINGUISHER));
        require(
            !extinguish.getConditions(this.maid)
                .get(0)
                .met(),
            "offhand cannot start extinguishing");
        inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(ModItems.EXTINGUISHER));
        TaskBowAttack bow = new TaskBowAttack();
        ItemStack arrows = new ItemStack(Items.arrow, 2);
        inventory.setInventorySlotContents(MaidInventory.OFF_HAND, arrows);
        require(
            extinguish.getConditions(this.maid)
                .get(0)
                .met(),
            "main hand extinguisher");
        require(
            !bow.getConditions(this.maid)
                .get(1)
                .met(),
            "arrows without bow");
        ItemStack weapon = new ItemStack(Items.bow);
        inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, weapon);
        require(
            bow.getConditions(this.maid)
                .get(1)
                .met(),
            "bow and arrows");
        ShotListener listener = new ShotListener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            bow.performRangedAttack(this.maid, this.target, 1.0F);
            require(listener.arrows == 1 && arrows.stackSize == 1 && weapon.getItemDamage() == 1, "cancelled bow");
            require(
                inventory.getStackInSlot(MaidInventory.OFF_HAND) == listener.replacement
                    && listener.replacement.stackSize == 3,
                "replacement ammunition untouched");
            TaskDanmakuAttack task = new TaskDanmakuAttack();
            ItemStack gohei = new ItemStack(ModItems.HAKUREI_GOHEI);
            gohei.setItemDamage(gohei.getMaxDamage());
            inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, gohei);
            task.performRangedAttack(this.maid, this.target, 1.0F);
            require(listener.shots == 1 && gohei.stackSize == 0, "cancelled danmaku breaks gohei");
            require(this.maid.getHeldItem() == listener.newWeapon, "replacement weapon untouched");
            this.maid.getBrain()
                .eraseMemory(MaidBrain.NEARBY_LIVING);
            task.performRangedAttack(this.maid, this.target, 1.0F);
            require(listener.shots == 1 && listener.newWeapon.getItemDamage() == 0, "no shot without memory");
            record("task_conditions_and_cancelled_shots");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }

    public final class ShotListener {

        final ItemStack replacement = new ItemStack(Items.arrow, 3);
        final ItemStack newWeapon = new ItemStack(ModItems.SANAE_GOHEI);
        int arrows;
        int shots;

        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            if (event.entity instanceof EntityMaidArrow) {
                ++arrows;
                event.setCanceled(true);
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.OFF_HAND, replacement);
            } else if (event.entity instanceof EntityDanmaku) {
                ++shots;
                event.setCanceled(true);
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.MAIN_HAND, newWeapon);
            }
        }
    }

    private void checkResistance(float expected, Block... blocks) {
        for (Block block : blocks) {
            float actual = block.getExplosionResistance(null, this.world, 32, 79, 32, X, Y, Z);
            require(actual == expected, block + " resistance=" + actual + " expected=" + expected);
        }
    }

    private void setup() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        checkResistance(0.2F, ModBlocks.MAID_BED, ModBlocks.SCARECROW);
        checkResistance(2, ModBlocks.ALTAR, ModBlocks.MAID_BEACON, ModBlocks.GARAGE_KIT, ModBlocks.STATUE);
        checkResistance(
            3,
            ModBlocks.KEYBOARD,
            ModBlocks.COMPUTER,
            ModBlocks.BOOKSHELF,
            ModBlocks.GOMOKU,
            ModBlocks.CCHESS,
            ModBlocks.WCHESS,
            ModBlocks.PICNIC_MAT,
            ModBlocks.SHRINE,
            ModBlocks.SNACK_CABINET);
        checkResistance(1200, ModBlocks.MODEL_SWITCHER);
        record("registered_block_resistance");
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        this.world.setWorldTime(1000L);
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        // Entity paths inspect followRange+16 around the maid; force the entire native search box.
        for (int cx = -4; cx <= 8; cx++) for (int cz = -4; cz <= 8; cz++) {
            if (held == 24) {
                ticket = ForgeChunkManager.requestTicket(this, this.world, ForgeChunkManager.Type.NORMAL);
                require(ticket != null, "allocate native search-area chunk ticket");
                this.tickets.add(ticket);
                held = 0;
            }
            this.world.theChunkProviderServer.loadChunk(cx, cz);
            ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(cx, cz));
            ++held;
        }
        for (int x = 8; x <= 112; x++) for (int z = 28; z <= 37; z++) {
            this.world.setBlock(x, 79, z, Blocks.stone);
            for (int y = 80; y <= 84; y++) this.world.setBlockToAir(x, y, z);
        }
        GeneralConfig.feedAnimalMaxNumber = 64;
    }

    private void fixture(String kind, int radius, boolean home, int targetDistance, boolean withOwner,
        double ownerOffset) {
        cleanup();
        GeneralConfig.maidWorkRange = radius;
        GeneralConfig.maidNonHomeRange = radius;
        this.owner = withOwner ? FakePlayerFactory.getMinecraft(this.world) : null;
        if (this.owner != null) this.owner.setPosition(X + ownerOffset, Y, Z);
        final EntityPlayer fixtureOwner = this.owner;
        this.maid = new EntityMaid(this.world) {

            @Override
            public EntityPlayer getOwner() {
                return fixtureOwner;
            }
        };
        this.maid.setPosition(X, Y, Z);
        this.maid.onGround = true;
        this.maid.setTamed(true);
        this.maid.setPickupEnabled(false);
        this.maid.setSchedule(MaidSchedule.ALL);
        this.maid.setHomeMode(home);
        String task;
        if ("attack".equals(kind)) {
            task = TaskAttack.ID;
            this.target = new EntityZombie(this.world);
            this.maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
        } else if ("shears".equals(kind)) {
            task = TaskShears.ID;
            this.target = new EntitySheep(this.world);
            this.maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.shears));
        } else if ("milk".equals(kind)) {
            task = TaskMilk.ID;
            this.target = new EntityCow(this.world);
            this.maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.bucket));
        } else {
            task = "touhou_little_maid:feed_animal";
            this.target = new EntityCow(this.world);
            this.maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.wheat, 8));
        }
        require(this.maid.setTask(task), "select registered task " + task);
        this.maid.forceSpawn = true;
        require(this.world.spawnEntityInWorld(this.maid), "spawn real maid");
        this.target.setPosition(X + targetDistance, Y, Z);
        this.target.onGround = true;
        if (this.target instanceof EntityAnimal) ((EntityAnimal) this.target).setGrowingAge(0);
        this.target.forceSpawn = true;
        require(this.world.spawnEntityInWorld(this.target), "spawn real target");
        this.maid.getBrain()
            .tick();
        this.goal = this.maid.getTask()
            .createTask(this.maid);
        require(this.goal != null, "production goal from registered task");
    }

    private void check(String kind, String label, int radius, boolean home, int distance, boolean expected) {
        fixture(kind, radius, home, distance, false, 0.0D);
        boolean sensed = this.maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .get()
            .contains(this.target);
        boolean found = this.goal.shouldExecute();
        require(found == expected, kind + "/" + label + " found=" + found + " sensed=" + sensed);
        if (found) {
            require(sensed, kind + "/" + label + " comes from actual Brain sensing");
            this.goal.startExecuting();
            require(this.goal.continueExecuting(), kind + "/" + label + " continues beyond old 24-block cap");
            this.goal.updateTask();
            PathEntity path = this.maid.getNavigator()
                .getPath();
            require(path != null && !path.isFinished(), kind + "/" + label + " installs a native route");
        }
        record(kind + "/" + label + " sensed=" + sensed + " found=" + found);
    }

    private void checkContinuation(String kind, boolean home) {
        fixture(kind, 8, home, 5, false, 0.0D);
        require(this.goal.shouldExecute(), kind + " starts with an in-range target");
        this.goal.startExecuting();
        this.target.setPosition(X + 30.0D, Y, Z);
        boolean continued = this.goal.continueExecuting();
        require(
            continued == !home,
            kind + " pursuit checks home restriction without adding a nonhome search-area gate");
        record(kind + "/" + (home ? "home_exit_stops" : "nonhome_tracking_has_no_new_range_gate"));
    }

    private void checkOwnerRange(boolean moveAfterSelection) {
        fixture("attack", 8, false, 6, true, moveAfterSelection ? 4.0D : -4.0D);
        require(
            this.maid.getBrain()
                .getMemory(MaidBrain.NEARBY_LIVING)
                .get()
                .contains(this.target),
            "owner-distance target remains inside the actual maid sensor");
        require(this.goal.shouldExecute() == moveAfterSelection, "melee uses owner-centered configured radius");
        if (moveAfterSelection) {
            this.goal.startExecuting();
            require(this.goal.continueExecuting(), "near-owner target continues");
            this.owner.setPosition(X - 4.0D, Y, Z);
            require(!this.goal.continueExecuting(), "owner movement invalidates a target beyond configured radius");
        }
        record("attack/owner_center_" + (moveAfterSelection ? "continuation" : "selection"));
    }

    private void checkOwnerlessAttackRange() {
        fixture("attack", 8, false, 6, false, 0.0D);
        require(this.goal.shouldExecute(), "ownerless melee starts inside current radius");
        this.goal.startExecuting();
        this.target.setPosition(X + 9.0D, Y, Z);
        require(!this.goal.continueExecuting(), "ownerless melee measures current maid-to-target distance");
        record("attack/ownerless_radius");
    }

    private void checkHomeMeleeDistance() {
        fixture("attack", 32, true, 30, false, 0.0D);
        require(this.goal.shouldExecute(), "home melee starts inside radius");
        this.goal.startExecuting();
        this.maid.setPosition(X - 4.0D, Y, Z);
        require(
            this.maid.isWithinHome(this.target) && this.maid.isWithinHomeDistanceCurrentPosition(),
            "both entities remain within the home sphere");
        require(!this.goal.continueExecuting(), "home melee also obeys upstream maid-to-target radius");
        record("attack/home_distance_uses_maid_center");
    }

    private void checkRidingAttack() {
        fixture("attack", 32, true, 1, false, 0.0D);
        EntityCow mount = new EntityCow(this.world);
        mount.setPosition(X, Y, Z);
        this.maid.mountEntity(mount);
        require(this.goal.shouldExecute(), "riding melee can select an adjacent target");
        this.goal.startExecuting();
        require(this.goal.continueExecuting(), "riding melee continues within reach");
        this.target.setPosition(X + 6.0D, Y, Z);
        require(!this.goal.continueExecuting(), "riding melee cannot begin a long-distance chase");
        this.maid.mountEntity(null);
        mount.setDead();
        record("attack/riding_reach_preserved");
    }

    private void checkCullingRange() {
        fixture("feed", 32, true, 7, false, 0.0D);
        GeneralConfig.feedAnimalMaxNumber = 3;
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.wheat, 8));
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
        this.goal = EntityAIMaidFeedAnimal.populationControl(this.maid);
        require(this.goal.shouldExecute(), "population control still selects an eligible animal inside eight blocks");
        this.goal.startExecuting();
        require(this.goal.continueExecuting(), "population control continues inside eight blocks");
        this.target.setPosition(X + 9.0D, Y, Z);
        require(!this.goal.continueExecuting(), "population control retains its separate upstream eight-block cap");
        record("feed/population_control_eight_block_cap");
    }

    private void record(String label) {
        ++this.cases;
        System.out.println("MAID_ENTITY_TASK_RANGE_CASE " + label);
    }

    private void cleanup() {
        if (this.goal != null) this.goal.resetTask();
        if (this.maid != null) this.maid.setDead();
        if (this.target != null) this.target.setDead();
        this.goal = null;
        this.maid = null;
        this.target = null;
    }

    private void finish(String result) {
        this.done = true;
        for (ForgeChunkManager.Ticket ticket : this.tickets) ForgeChunkManager.releaseTicket(ticket);
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException(failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
