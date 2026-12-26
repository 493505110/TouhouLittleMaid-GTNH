package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.material.Material;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAmbient;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBreath;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidSwimPathFinder;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.gtnewhorizon.gtnhlib.blockpos.BlockPos;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Isolated Forge 1.7.10 regression for the maid's underwater escape AI. */
@Mod(
    modid = "tlm_swim_smoke",
    name = "Maid swim smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSwimSmoke {

    private static final int START_TICK = 40;
    private static final int TIMEOUT_TICKS = 600;
    private static final int WATER_MIN_Y = 80;
    private static final int WATER_MAX_Y = 86;
    private static final int CEILING_Y = 87;

    private WorldServer world;
    private EntityMaid maid;
    private EntityMaid homeMaid;
    private BreathProbe breathItemMaid;
    private AirExitProbe airExitMaid;
    private EntityAIMaidBreath airExitBreath;
    private MaidBreathNutritionSmoke breathNutrition;
    private EntityPlayer breathOwner;
    private Vec3 breathOwnerStart;
    private ForgeChunkManager.Ticket chunkTicket;
    private int serverTicks;
    private int scenarioTicks;
    private int minimumAir = 300;
    private int homeMinimumAir = 300;
    private float startingHealth;
    private boolean started;
    private boolean done;
    private boolean homeEscaped;
    private boolean breathItemRefilled;
    private boolean breathItemFinished;
    private int breathItemRefillTick;
    private int breathItemSwimRequests;
    private long airExitStartTick;
    private int airExitMinimumAir = 300;
    private boolean airExitFirstRequestChecked;
    private boolean airExitWorldFinished;
    private final BreathProbe[] protectedDrinkers = new BreathProbe[2];
    private final int[] protectionStartTicks = new int[2];
    private final int[] protectionSwimRequests = new int[2];
    private final boolean[] protectedDrinksFinished = new boolean[2];

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        MaidBreathNutritionSmoke.registerItems();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(this, (tickets, loadedWorld) -> {
            for (ForgeChunkManager.Ticket ticket : tickets) {
                ForgeChunkManager.releaseTicket(ticket);
            }
        });
    }

    private void setup() {
        long seed = Long.getLong("tlm.swim.seed", 0L);
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000);

        chunkTicket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
        require(chunkTicket != null, "chunk loading ticket");
        for (int x = 1; x <= 4; x++) {
            for (int z = 1; z <= 3; z++) {
                ForgeChunkManager.forceChunk(chunkTicket, new ChunkCoordIntPair(x, z));
            }
        }
        for (int x = 0; x <= 4; x++) {
            for (int z = 0; z <= 4; z++) {
                world.theChunkProviderServer.loadChunk(x, z);
            }
        }

        testAirSearchBounds();
        testSwimJumpRequiresFinishedNavigation();
        buildPool();
        setupHomeBreathRescue();
        MaidBreathNutritionSmoke.testStart(world);
        breathNutrition = new MaidBreathNutritionSmoke(world);
        breathNutrition.start();
        testBreathAirStop();
        testBreathProtection();
        setupBreathItemRefill();
        setupProtectedDrinkers();
        setupAirExitEscape();
        Random random = new Random(seed);
        maid = new EntityMaid(world);
        maid.getRNG()
            .setSeed(seed);
        maid.setPosition(28.5D + random.nextInt(2), WATER_MIN_Y, 28.5D + random.nextInt(4));
        maid.setAir(80);
        maid.setHealth(maid.getMaxHealth());
        require(maid.isInsideOfMaterial(Material.water), "maid must start submerged");
        require(world.spawnEntityInWorld(maid), "spawn maid");
        startingHealth = maid.getHealth();
        started = true;
        System.out
            .println("MAID_SWIM_START seed=" + seed + " x=" + maid.posX + " z=" + maid.posZ + " air=" + maid.getAir());
    }

    private void setupHomeBreathRescue() {
        for (int x = 51; x <= 57; x++) {
            for (int z = 27; z <= 33; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                boolean wall = x == 51 || x == 57 || z == 27 || z == 33;
                for (int y = 80; y <= 85; y++) {
                    world.setBlock(x, y, z, y > 83 ? Blocks.air : wall ? Blocks.stone : Blocks.water);
                }
            }
        }
        for (int x = 70; x <= 78; x++) {
            for (int z = 26; z <= 34; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                for (int y = 80; y <= 82; y++) world.setBlock(x, y, z, Blocks.air);
            }
        }

        breathOwner = FakePlayerFactory.getMinecraft(world);
        breathOwnerStart = Vec3.createVectorHelper(breathOwner.posX, breathOwner.posY, breathOwner.posZ);
        breathOwner.setPosition(74.5D, 80.0D, 30.5D);
        require(!breathOwner.isInsideOfMaterial(Material.water), "rescue owner is dry");
        homeMaid = new EntityMaid(world) {

            @Override
            public EntityPlayer getOwner() {
                return breathOwner;
            }
        };
        homeMaid.setMaidOwner(breathOwner);
        homeMaid.setPosition(54.5D, 80.0D, 30.5D);
        homeMaid.setAir(80);
        homeMaid.setHomeMode(true);
        require(homeMaid.isHomeMode() && !homeMaid.isWithinHome(breathOwner), "dry owner is outside active home");
        require(world.spawnEntityInWorld(homeMaid), "spawn home breath probe");
        require(homeMaid.isInsideOfMaterial(Material.water), "home breath probe is submerged");
        require(
            !new MaidSwimPathFinder(homeMaid).findAir()
                .isEmpty(),
            "home breath has a real local air route");

        EntityAIMaidBreath breath = new EntityAIMaidBreath(homeMaid);
        homeMaid.getRNG()
            .setSeed(13L);
        require(breath.shouldExecute(), "home mode permits low-air escape");
        breath.startExecuting();
        breath.updateTask();
        require(homeMaid.getDistanceSq(54.5D, 80.0D, 30.5D) < 1.0E-8D, "home breath does not teleport to owner");
        require(
            homeMaid.getBrain()
                .getMemory(MaidBrain.GOING_TO_BREATH)
                .orElse(false) && homeMaid.motionY > 0.0D,
            "home breath keeps its local route and upward movement");
        homeMaid.moveEntity(homeMaid.motionX, homeMaid.motionY, homeMaid.motionZ);
        require(homeMaid.posY > 80.0D, "home breath makes an actual local movement step");

        // Toggle the live goal without resetting its route or waiting for another AI start.
        homeMaid.setHomeMode(false);
        homeMaid.getRNG()
            .setSeed(13L);
        for (int i = 0; i < 16 && homeMaid.isInsideOfMaterial(Material.water); i++) breath.updateTask();
        requireDryOwnerRescue("live home toggle");
        breath.resetTask();

        homeMaid.setPosition(54.5D, 80.0D, 30.5D);
        homeMaid.setAir(80);
        homeMaid.getRNG()
            .setSeed(13L);
        require(breath.shouldExecute(), "follow mode permits low-air rescue");
        breath.startExecuting();
        breath.updateTask();
        requireDryOwnerRescue("initial follow mode");
        breath.resetTask();

        // The registered production goal now has to finish home-mode escape through real world ticks.
        homeMaid.setPosition(54.5D, 80.0D, 30.5D);
        homeMaid.motionX = homeMaid.motionY = homeMaid.motionZ = 0.0D;
        homeMaid.setAir(80);
        homeMaid.setHomeMode(true);
        require(homeMaid.isHomeMode(), "restore home mode for world-tick escape");
        System.out.println("MAID_SWIM_HOME_BREATH_GATE_PASS homeRoute=true toggleRescue=true followRescue=true");
    }

    private void requireDryOwnerRescue(String label) {
        require(
            !homeMaid.isInsideOfMaterial(Material.water) && homeMaid.getDistanceSqToEntity(breathOwner) < 32.0D,
            "breath teleports near dry owner: " + label);
        require(
            !homeMaid.getBrain()
                .getMemory(MaidBrain.GOING_TO_BREATH)
                .orElse(false),
            "breath rescue clears local escape memory: " + label);
    }

    private void checkHomeBreathEscape() {
        if (homeEscaped) return;
        require(homeMaid.isEntityAlive() && homeMaid.isHomeMode(), "home escape stays alive in home mode");
        require(homeMaid.getHealth() == homeMaid.getMaxHealth(), "home escape avoids drowning damage");
        require(homeMaid.getDistanceSqToEntity(breathOwner) > 64.0D, "home escape stays away from dry owner");
        homeMinimumAir = Math.min(homeMinimumAir, homeMaid.getAir());
        if (homeMaid.getAir() == 300 && !homeMaid.isInsideOfMaterial(Material.water)) {
            require(
                homeMaid.posY > 81.0D && Math.abs(homeMaid.posX - 54.5D) < 1.0D
                    && Math.abs(homeMaid.posZ - 30.5D) < 1.0D,
                "home escape reaches air through its local water column");
            homeEscaped = true;
            System.out.println(
                "MAID_SWIM_HOME_BREATH_WORLD_PASS ticks=" + scenarioTicks
                    + " minAir="
                    + homeMinimumAir
                    + " health="
                    + homeMaid.getHealth());
            homeMaid.setDead();
        }
    }

    private void cleanupHomeBreath() {
        if (airExitMaid != null) {
            if (airExitBreath != null) {
                airExitMaid.tasks.removeTask(airExitBreath);
                airExitBreath.resetTask();
            }
            airExitMaid.setDead();
            world.removeEntity(airExitMaid);
        }
        if (breathNutrition != null) breathNutrition.close();
        if (homeMaid != null) homeMaid.setDead();
        if (breathItemMaid != null) breathItemMaid.setDead();
        for (BreathProbe probe : protectedDrinkers) {
            if (probe != null) probe.setDead();
        }
        if (breathOwner != null && breathOwnerStart != null) {
            breathOwner.setPosition(breathOwnerStart.xCoord, breathOwnerStart.yCoord, breathOwnerStart.zCoord);
        }
    }

    private void testBreathAirStop() {
        for (int restoredAir : new int[] { 290, 300 }) {
            BreathProbe probe = new BreathProbe(world);
            EntityAIMaidBreath breath = new EntityAIMaidBreath(probe);
            EntityAITasks scheduler = new EntityAITasks(world.theProfiler);
            scheduler.addTask(0, breath);
            try {
                probe.setPosition(52.5D, 80.0D, 28.5D);
                probe.setAir(80);
                probe.getBrain()
                    .tick();
                require(probe.isInsideOfMaterial(Material.water), "air-stop probe is submerged");
                scheduler.onUpdateTasks();
                require(goingToBreath(probe) && probe.swimRequests > 0, "air-stop starts a real local route");
                EntityAIMaidAmbient ambient = new EntityAIMaidAmbient(probe, false);
                require(!ambient.shouldExecute(), "active breath route blocks ambient behavior");
                int requests = probe.swimRequests;
                probe.setAir(289);
                scheduler.onUpdateTasks();
                require(goingToBreath(probe) && probe.swimRequests > requests, "air 289 keeps the active route");
                requests = probe.swimRequests;
                probe.setAir(restoredAir);
                for (int tick = 0; tick < 6; tick++) {
                    scheduler.onUpdateTasks();
                    require(!goingToBreath(probe), "breath clears route memory at air=" + restoredAir);
                    require(probe.swimRequests == requests, "breath stops issuing swim requests at air=" + restoredAir);
                }
                require(ambient.shouldExecute(), "recovered air releases ambient behavior");
                probe.setAir(99);
                for (int tick = 0; tick < 3; tick++) scheduler.onUpdateTasks();
                require(goingToBreath(probe) && probe.swimRequests > requests, "air 99 can restart after recovery");
            } finally {
                scheduler.removeTask(breath);
                probe.setDead();
            }
        }
        testRefilledItemInterruption();
        System.out.println("MAID_SWIM_AIR_STOP_PASS keep=289 stop=290,300 restart=99 scheduler=true ambient=true");
    }

    private void testRefilledItemInterruption() {
        BreathProbe probe = new BreathProbe(world);
        EntityAIMaidBreath breath = new EntityAIMaidBreath(probe);
        EntityAITasks scheduler = new EntityAITasks(world.theProfiler);
        scheduler.addTask(0, breath);
        final int[] idleTicks = { 0 };
        EntityAIBase idle = new EntityAIBase() {

            @Override
            public boolean shouldExecute() {
                return true;
            }

            @Override
            public void updateTask() {
                idleTicks[0]++;
            }
        };
        idle.setMutexBits(7);
        scheduler.addTask(1, idle);
        try {
            probe.setPosition(52.5D, 80.0D, 28.5D);
            probe.setAir(80);
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick));
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.flint));
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, breathingPotion());
            scheduler.onUpdateTasks();
            require(
                probe.isUsingItem() && goingToBreath(probe) && idleTicks[0] == 0,
                "active drinking owns the movement mutex");
            probe.setAir(290);
            scheduler.onUpdateTasks();
            require(probe.isUsingItem() && !goingToBreath(probe), "refill stops route without cancelling item use");
            probe.setAir(289);
            probe.stopUsingItem();
            require(!breath.continueExecuting(), "interrupted refilled item use releases the breath goal");
            for (int tick = 0; tick < 6; tick++) scheduler.onUpdateTasks();
            require(
                idleTicks[0] > 0 && !goingToBreath(probe),
                "interrupted refill releases the actual scheduler mutex");
            require(
                countItems(probe, Items.potionitem) == 1 && countItems(probe, Items.glass_bottle) == 0
                    && countItems(probe, Items.flint) == 0
                    && probe.getItemInHand(MaidInventory.OFF_HAND)
                        .getItem() == Items.potionitem
                    && probe.getHideInv()
                        .getStackInSlot(0) != null
                    && probe.getHideInv()
                        .getStackInSlot(0)
                        .getItem() == Items.flint
                    && probe.getHideInv()
                        .getStackInSlot(0).stackSize == 1,
                "cancelled use retains its potion in hand and displaced item in hidden storage");
            probe.setAir(99);
            for (int tick = 0; tick < 3; tick++) scheduler.onUpdateTasks();
            require(probe.isUsingItem() && goingToBreath(probe), "new low-air start clears the old recovery latch");
            System.out.println("MAID_SWIM_AIR_REFILL_CANCEL_PASS air=289 mutexReleased=true unconsumed=1 restart=99");
        } finally {
            scheduler.removeTask(breath);
            scheduler.removeTask(idle);
            probe.setDead();
        }
    }

    private void testBreathProtection() {
        for (boolean bauble : new boolean[] { false, true }) {
            BreathProbe probe = new BreathProbe(world);
            EntityAIMaidBreath breath = new EntityAIMaidBreath(probe);
            EntityAITasks scheduler = new EntityAITasks(world.theProfiler);
            scheduler.addTask(0, breath);
            try {
                probe.setPosition(52.5D, 80.0D, 28.5D);
                probe.setAir(80);
                probe.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.flint));
                probe.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick));
                probe.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, breathingPotion());
                scheduler.onUpdateTasks();
                require(
                    probe.isUsingItem() && goingToBreath(probe) && probe.swimRequests > 0,
                    "protection probe starts drinking with a real route");
                int requests = probe.swimRequests;
                setBreathProtection(probe, bauble, true);
                for (int tick = 0; tick < 3; tick++) {
                    scheduler.onUpdateTasks();
                    require(
                        probe.isUsingItem() && !goingToBreath(probe),
                        "protection clears route while drinking bauble=" + bauble);
                    require(probe.swimRequests == requests, "protected drinker issues no new swim request");
                }
                setBreathProtection(probe, bauble, false);
                scheduler.onUpdateTasks();
                require(
                    goingToBreath(probe) && probe.swimRequests > requests,
                    "low-air protection removal immediately finds a new route");
                probe.setAir(150);
                setBreathProtection(probe, bauble, true);
                scheduler.onUpdateTasks();
                require(!goingToBreath(probe), "protection stops an existing route below recovered-air threshold");
                requests = probe.swimRequests;
                setBreathProtection(probe, bauble, false);
                for (int tick = 0; tick < 3; tick++) scheduler.onUpdateTasks();
                require(
                    probe.isUsingItem() && !goingToBreath(probe) && probe.swimRequests == requests,
                    "protection removal with air 150 does not restart escape");
                probe.setAir(99);
                scheduler.onUpdateTasks();
                require(
                    goingToBreath(probe) && probe.swimRequests > requests,
                    "protection recovery latch releases immediately at air 99");
                setBreathProtection(probe, bauble, true);
                scheduler.onUpdateTasks();
                probe.stopUsingItem();
                for (int tick = 0; tick < 6; tick++) scheduler.onUpdateTasks();
                require(
                    !goingToBreath(probe) && !probe.isUsingItem() && !breath.shouldExecute(),
                    "protected cancelled use leaves no active escape");
                require(
                    countItems(probe, Items.potionitem) == 1 && countItems(probe, Items.glass_bottle) == 0
                        && countItems(probe, Items.flint) == 0
                        && probe.getItemInHand(MaidInventory.OFF_HAND)
                            .getItem() == Items.potionitem
                        && probe.getHideInv()
                            .getStackInSlot(0) != null
                        && probe.getHideInv()
                            .getStackInSlot(0)
                            .getItem() == Items.flint
                        && probe.getHideInv()
                            .getStackInSlot(0).stackSize == 1,
                    "protected cancelled use retains its potion and displaced hidden item");
            } finally {
                scheduler.removeTask(breath);
                setBreathProtection(probe, bauble, false);
                probe.setDead();
            }
        }
        System.out.println(
            "MAID_SWIM_PROTECTION_STOP_PASS types=effect,bauble lowRestart=80 highWait=150 restart=99 cancel=true");
    }

    private static void setBreathProtection(EntityMaid probe, boolean bauble, boolean enabled) {
        if (bauble) {
            probe.getBaubleInventory()
                .setInventorySlotContents(0, enabled ? new ItemStack(ModItems.DROWN_PROTECT_BAUBLE) : null);
            require(
                (probe.getBaubleInventory()
                    .findEquipped(ModItems.DROWN_PROTECT_BAUBLE) >= 0) == enabled,
                "real unlocked bauble slot matches requested protection");
        } else if (enabled) {
            probe.addPotionEffect(new PotionEffect(Potion.waterBreathing.id, 1200));
            require(probe.isPotionActive(Potion.waterBreathing.id), "external water breathing was applied");
        } else {
            probe.removePotionEffect(Potion.waterBreathing.id);
        }
    }

    private void setupProtectedDrinkers() {
        for (int index = 0; index < protectedDrinkers.length; index++) {
            BreathProbe probe = new BreathProbe(world);
            protectedDrinkers[index] = probe;
            probe.setPosition(56.5D, 80.0D, 28.5D + index * 4.0D);
            probe.setAir(80);
            probe.setHomeMode(true);
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick));
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.flint));
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, breathingPotion());
            require(world.spawnEntityInWorld(probe), "spawn externally protected drinker");
        }
    }

    private void checkProtectedDrinkers() {
        for (int index = 0; index < protectedDrinkers.length; index++) {
            if (protectedDrinksFinished[index]) continue;
            BreathProbe probe = protectedDrinkers[index];
            require(
                scenarioTicks < 60 && probe.isEntityAlive() && probe.getHealth() == probe.getMaxHealth(),
                "protected drinker completes alive without damage");
            if (protectionStartTicks[index] == 0) {
                if (!probe.isUsingItem()) continue;
                require(
                    goingToBreath(probe) && probe.swimRequests > 0,
                    "world-tick drinker has a route before protection");
                setBreathProtection(probe, index == 1, true);
                protectionStartTicks[index] = scenarioTicks;
                protectionSwimRequests[index] = probe.swimRequests;
                continue;
            }
            require(!goingToBreath(probe), "world-tick protection clears escape memory");
            if (probe.isUsingItem()) {
                require(
                    probe.getAir() < 100 && probe.isInsideOfMaterial(Material.water)
                        && probe.swimRequests == protectionSwimRequests[index],
                    "protected low-air world-tick drinking continues without escape requests");
                continue;
            }
            if (probe.getItemInHand(MaidInventory.OFF_HAND) == null) continue;
            require(
                probe.isPotionActive(Potion.waterBreathing.id) && countItems(probe, Items.potionitem) == 0
                    && countItems(probe, Items.glass_bottle) == 1
                    && countItems(probe, Items.stick) == 1
                    && countItems(probe, Items.flint) == 1
                    && probe.getHeldItem()
                        .getItem() == Items.stick
                    && probe.getItemInHand(MaidInventory.OFF_HAND)
                        .getItem() == Items.flint,
                "protected drinker consumes normally and restores bottle and hands");
            protectedDrinksFinished[index] = true;
            System.out.println(
                "MAID_SWIM_PROTECTED_ITEM_PASS type=" + (index == 1 ? "bauble" : "effect")
                    + " ticks="
                    + scenarioTicks
                    + " consumed=1 bottle=1 handsRestored=true");
            probe.setDead();
        }
    }

    private void setupBreathItemRefill() {
        breathItemMaid = new BreathProbe(world);
        breathItemMaid.setPosition(52.5D, 80.0D, 28.5D);
        breathItemMaid.setAir(80);
        breathItemMaid.setHomeMode(true);
        breathItemMaid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick));
        breathItemMaid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.flint));
        breathItemMaid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, breathingPotion());
        require(world.spawnEntityInWorld(breathItemMaid), "spawn drinking air-refill probe");
    }

    private static ItemStack breathingPotion() {
        ItemStack potion = new ItemStack(Items.potionitem);
        NBTTagList effects = new NBTTagList();
        effects.appendTag(
            new PotionEffect(Potion.waterBreathing.id, 1200).writeCustomPotionEffectToNBT(new NBTTagCompound()));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("CustomPotionEffects", effects);
        potion.setTagCompound(tag);
        return potion;
    }

    private void checkBreathItemRefill() {
        if (breathItemFinished) return;
        require(
            breathItemMaid.isEntityAlive() && breathItemMaid.getHealth() == breathItemMaid.getMaxHealth(),
            "air-refill drinker stays alive without damage");
        require(scenarioTicks < 60, "air-refill drinking completes in time");
        if (!breathItemRefilled) {
            if (!breathItemMaid.isUsingItem()) return;
            require(
                breathItemMaid.isInsideOfMaterial(Material.water) && goingToBreath(breathItemMaid)
                    && breathItemMaid.swimRequests > 0,
                "drinker has an active route before refill");
            breathItemRefilled = true;
            breathItemRefillTick = scenarioTicks;
            breathItemSwimRequests = breathItemMaid.swimRequests;
            // Vanilla consumes one air before the next AI update, so that update sees exactly 290.
            breathItemMaid.setAir(291);
            return;
        }
        if (!breathItemMaid.isPotionActive(Potion.waterBreathing.id)) {
            require(breathItemMaid.isUsingItem(), "air refill does not interrupt drinking");
            require(!goingToBreath(breathItemMaid), "air refill clears route memory while drinking");
            require(
                breathItemMaid.swimRequests == breathItemSwimRequests,
                "drinking keeps its route stopped after air falls below 290");
            if (scenarioTicks == breathItemRefillTick + 1) {
                require(breathItemMaid.getAir() == 290, "world-tick drinking refill exercises exact 290 boundary");
            }
            if (scenarioTicks == breathItemRefillTick + 2) {
                require(
                    breathItemMaid.isInsideOfMaterial(Material.water) && breathItemMaid.getAir() == 289,
                    "drinker remains submerged as recovered air falls to 289");
            }
            return;
        }
        require(!breathItemMaid.isUsingItem(), "water breathing is applied at normal consumption completion");
        if (breathItemMaid.getItemInHand(MaidInventory.OFF_HAND) == null) return;
        require(
            countItems(breathItemMaid, Items.potionitem) == 0 && countItems(breathItemMaid, Items.glass_bottle) == 1,
            "drinking consumes one potion and returns one bottle");
        require(
            breathItemMaid.getHeldItem()
                .getItem() == Items.stick
                && breathItemMaid.getItemInHand(MaidInventory.OFF_HAND)
                    .getItem() == Items.flint
                && countItems(breathItemMaid, Items.stick) == 1
                && countItems(breathItemMaid, Items.flint) == 1,
            "drinking restores displaced hands without duplication");
        require(!goingToBreath(breathItemMaid), "finished drinker leaves no breath route memory");
        breathItemFinished = true;
        System.out.println(
            "MAID_SWIM_AIR_REFILL_ITEM_PASS ticks=" + scenarioTicks
                + " stop=290 hysteresis=true consumed=1 bottle=1 handsRestored=true");
        breathItemMaid.setDead();
    }

    private static boolean goingToBreath(EntityMaid probe) {
        return probe.getBrain()
            .getMemory(MaidBrain.GOING_TO_BREATH)
            .orElse(false);
    }

    private static int countItems(EntityMaid probe, Item item) {
        int count = 0;
        MaidInventory inventory = probe.getMaidInventory();
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) count += stack.stackSize;
        }
        return count;
    }

    private static final class BreathProbe extends EntityMaid {

        private int swimRequests;

        private BreathProbe(World world) {
            super(world);
        }

        @Override
        public void swimTowards(double x, double y, double z) {
            swimRequests++;
            super.swimTowards(x, y, z);
        }
    }

    private void testAirSearchBounds() {
        testLongAirRoute();
        testHorizontalAndVerticalRange();
        testSearchBeyondVisitCutoff();
        testSeaLevelFallback();
        WorldServer original = world;
        try {
            world = MinecraftServer.getServer()
                .worldServerForDimension(1);
            world.theChunkProviderServer.loadChunk(3, 3);
            int y = world.provider.getAverageGroundLevel() + 1;
            require(y != original.provider.getAverageGroundLevel() + 1, "distinct dimension fallback planes");
            testSeaLevelFallback();
            testSeaLevelShaft(52, 52, y, y + 25, false);
            for (int x = 50; x <= 54; x++) for (int z = 50; z <= 54; z++) {
                world.setBlock(x, y, z, Blocks.stone);
                world.setBlock(x, y + 1, z, Blocks.stone);
            }
            EntityMaid trapped = new EntityMaid(world);
            trapped.setPosition(52.5, y + 21, 52.5);
            trapped.setAir(60);
            require(
                new MaidSwimPathFinder(trapped).findAir()
                    .isEmpty(),
                "sealed shaft has no route");
            EntityAIMaidBreath breath = new EntityAIMaidBreath(trapped);
            require(breath.shouldExecute(), "low air starts escape");
            breath.startExecuting();
            breath.updateTask();
            require(
                trapped.motionY >= 0.18D && !trapped.getBrain()
                    .getMemory(MaidBrain.GOING_TO_BREATH)
                    .isPresent(),
                "no-route upward impulse without stale route memory");
            System.out.println("SWIM_DIMENSION_NO_ROUTE_PASS y=" + y);
        } finally {
            world = original;
        }
        testTargetPathBeyondStepLimit();
        testSurfaceMalusTieBreak();
        testBoardingTargetBias();
        testBoardingStartOffset();
        testBoardingHorizontalStartOffset();
        testBoardingDiagonalTarget();
        testBoardingTargetYOffset();
        testAirExitChoice();
        System.out.println(
            "MAID_SWIM_UPSTREAM_SEARCH_PASS airSteps>24 range=horizontal16/vertical16 airVisits>1024"
                + " seaLevelCenter=1 seaLevelSquare=1 targetSteps>24");
    }

    private void testAirExitChoice() {
        buildAirExitPool();
        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(70.5D, 80.0D, 49.5D);
        require(probe.isInsideOfMaterial(Material.water), "air-exit choice probe starts submerged");
        Deque<Vec3> sideRoute = new MaidSwimPathFinder(probe).findAir();
        require(sideRoute.size() == 3, "nearer side air exit wins over an unobstructed five-step surface");
        Vec3 sideEnd = sideRoute.getLast();
        require(
            sideEnd.xCoord == 72.5D && sideEnd.yCoord == 81.0D && sideEnd.zCoord == 49.5D,
            "three-step route ends inside the side air chamber");
        Vec3 first = sideRoute.getFirst();
        require(
            first.xCoord == 71.5D && first.yCoord == 80.0D && first.zCoord == 49.5D,
            "side air route moves horizontally before rising");

        world.setBlock(72, 82, 49, Blocks.stone);
        Deque<Vec3> upperRoute = new MaidSwimPathFinder(probe).findAir();
        require(upperRoute.size() == 5, "blocked side air exit leaves the five-step surface route");
        Vec3 upperEnd = upperRoute.getLast();
        require(
            upperEnd.xCoord == 70.5D && upperEnd.yCoord == 85.0D && upperEnd.zCoord == 49.5D,
            "blocked side route ends at the open surface directly above the start");
        world.setBlock(72, 82, 49, Blocks.air);
        System.out.println("MAID_SWIM_AIR_EXIT_CHOICE_PASS sideSteps=3 upperSteps=5 first=east blockedSide=upper");
    }

    private void buildAirExitPool() {
        for (int x = 68; x <= 74; x++) {
            for (int z = 47; z <= 51; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                boolean wall = x == 68 || x == 74 || z == 47 || z == 51;
                for (int y = 80; y <= 86; y++) {
                    world.setBlock(x, y, z, wall ? Blocks.stone : y == 86 ? Blocks.air : Blocks.water);
                }
                world.setBlock(x, 87, z, Blocks.air);
            }
        }
        // Seal the diving bell on all four sides and above; its only entrance remains underwater.
        for (int y = 82; y <= 86; y++) {
            world.setBlock(71, y, 49, Blocks.stone);
            world.setBlock(73, y, 49, Blocks.stone);
            world.setBlock(72, y, 48, Blocks.stone);
            world.setBlock(72, y, 50, Blocks.stone);
            world.setBlock(72, y, 49, y <= 83 ? Blocks.air : Blocks.stone);
        }
    }

    private void setupAirExitEscape() {
        airExitMaid = new AirExitProbe(world);
        airExitMaid.setPosition(70.5D, 80.0D, 49.5D);
        airExitMaid.setHomeMode(true);
        airExitMaid.setAir(80);
        airExitMaid.setHealth(20.0F);
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<>(airExitMaid.tasks.taskEntries)) {
            airExitMaid.tasks.removeTask(entry.action);
        }
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<>(airExitMaid.targetTasks.taskEntries)) {
            airExitMaid.targetTasks.removeTask(entry.action);
        }
        airExitBreath = new EntityAIMaidBreath(airExitMaid);
        airExitMaid.tasks.addTask(0, airExitBreath);
        require(airExitBreath.shouldExecute(), "native air-exit probe can start its production breath goal");
        require(airExitMaid.swimRequests == 0, "air-exit goal has not been manually advanced");
        airExitMaid.forceSpawn = true;
        require(world.spawnEntityInWorld(airExitMaid), "spawn native air-exit world probe");
        airExitStartTick = world.getTotalWorldTime();
    }

    private void checkAirExitEscape() {
        if (airExitWorldFinished) return;
        int elapsed = (int) (world.getTotalWorldTime() - airExitStartTick);
        require(elapsed > 0 && elapsed < 100, "air-exit world probe completes within its low-air budget");
        require(airExitMaid.isEntityAlive() && airExitMaid.getHealth() == 20.0F, "side air escape preserves health 20");
        require(airExitMaid.isHomeMode() && !airExitMaid.isUsingItem(), "side air escape uses no owner rescue or item");
        require(
            world.getBlock(72, 82, 49) == Blocks.air && world.getBlock(72, 83, 49) == Blocks.air,
            "side air chamber remains dry during real world ticks");
        require(airExitMaid.posY < 83.0D, "side air escape never reaches the farther upper surface");
        airExitMinimumAir = Math.min(airExitMinimumAir, airExitMaid.getAir());
        if (!airExitFirstRequestChecked && airExitMaid.swimRequests > 0) {
            require(
                airExitMaid.firstSwimX > 0.0D && Math.abs(airExitMaid.firstSwimY) < 1.0E-8D
                    && Math.abs(airExitMaid.firstSwimZ) < 1.0E-8D,
                "first world-tick breath swim request points east without rising");
            airExitFirstRequestChecked = true;
        }
        if (airExitMaid.getAir() == 300 && !airExitMaid.isInsideOfMaterial(Material.water)) {
            require(
                airExitFirstRequestChecked && airExitMinimumAir < 80,
                "native breath selector drove the side escape");
            require(
                Math.abs(airExitMaid.posX - 72.5D) < 0.5D && airExitMaid.posY > 80.0D
                    && Math.abs(airExitMaid.posZ - 49.5D) < 0.5D,
                "real world movement reaches the nearer side air chamber");
            airExitWorldFinished = true;
            System.out.println(
                "MAID_SWIM_AIR_EXIT_WORLD_PASS ticks=" + elapsed
                    + " minAir="
                    + airExitMinimumAir
                    + " health="
                    + airExitMaid.getHealth()
                    + " first=east exit=side");
            airExitMaid.setDead();
        }
    }

    private static final class AirExitProbe extends EntityMaid {

        private int swimRequests;
        private double firstSwimX;
        private double firstSwimY;
        private double firstSwimZ;

        private AirExitProbe(World world) {
            super(world);
        }

        @Override
        public void swimTowards(double x, double y, double z) {
            if (swimRequests++ == 0) {
                firstSwimX = x;
                firstSwimY = y;
                firstSwimZ = z;
            }
            super.swimTowards(x, y, z);
        }
    }

    private void testSwimJumpRequiresFinishedNavigation() {
        int x = 72;
        int y = 80;
        int z = 72;
        world.setBlock(x, y, z, Blocks.lava);
        world.setBlock(x, y + 1, z, Blocks.lava);

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(x + 0.5D, y, z + 0.5D);
        require(probe.handleLavaMovement(), "swim-jump probe overlaps lava");
        EntityAISwimming swimGoal = null;
        for (net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry entry : probe.tasks.taskEntries) {
            if (entry.action instanceof EntityAISwimming) {
                swimGoal = (EntityAISwimming) entry.action;
                break;
            }
        }
        require(swimGoal != null, "maid swim-jump goal is registered");

        PathEntity path = new PathEntity(new PathPoint[] { new PathPoint(x, y, z), new PathPoint(x + 1, y, z) });
        require(
            probe.getNavigator()
                .setPath(path, 1.0D),
            "unfinished navigation path is installed");
        require(
            !probe.getNavigator()
                .noPath(),
            "lava probe has an unfinished navigation path");
        require(!swimGoal.shouldExecute(), "lava swimming must not start while navigation is active");
        require(
            probe.getNavigator()
                .getPath() == path && path.getCurrentPathIndex() == 0,
            "swim-jump eligibility leaves the active navigation path untouched");

        probe.getNavigator()
            .clearPathEntity();
        require(
            probe.getNavigator()
                .noPath(),
            "lava probe navigation is complete");
        require(swimGoal.shouldExecute(), "lava swimming may start after navigation completes");
        System.out.println("MAID_SWIM_NAVIGATION_GATE_PASS lavaActivePath=true completedPath=true");

        world.setBlock(x, y, z, Blocks.air);
        world.setBlock(x, y + 1, z, Blocks.air);
    }

    private void testSeaLevelFallback() {
        int targetY = world.provider.getAverageGroundLevel() + 1;
        int startY = targetY + 25;
        testSeaLevelShaft(52, 52, targetY, startY, false);

        EntityMaid centerProbe = new EntityMaid(world);
        centerProbe.setPosition(52.5D, startY, 52.5D);
        Deque<Vec3> centerRoute = new MaidSwimPathFinder(centerProbe).findAir();
        require(centerRoute.size() == 25, "sea-level center fallback exits beyond the normal vertical search range");
        Vec3 centerEnd = centerRoute.getLast();
        require(
            centerEnd.xCoord == 52.5D && centerEnd.yCoord == targetY && centerEnd.zCoord == 52.5D,
            "sea-level fallback first targets the current x/z column");
        clearSeaLevelShaft(52, 52, targetY, startY);

        testSeaLevelShaft(58, 52, targetY, startY, true);
        EntityMaid squareProbe = new EntityMaid(world);
        squareProbe.setPosition(58.5D, startY, 52.5D);
        Deque<Vec3> squareRoute = new MaidSwimPathFinder(squareProbe).findAir();
        require(!squareRoute.isEmpty(), "sea-level 5x5 fallback finds an alternate air column");
        Vec3 squareEnd = squareRoute.getLast();
        require(
            squareEnd.yCoord == targetY && (squareEnd.xCoord != 58.5D || squareEnd.zCoord != 52.5D)
                && Math.abs(squareEnd.xCoord - 58.5D) <= 2.0D
                && Math.abs(squareEnd.zCoord - 52.5D) <= 2.0D,
            "sea-level fallback searches only the upstream 5x5 horizontal plane");
        clearSeaLevelShaft(58, 52, targetY, startY);
        System.out.println(
            "MAID_SWIM_SEA_LEVEL_FALLBACK_PASS centerSteps=" + centerRoute.size() + " square=5x5 y=" + targetY);
    }

    private void testSeaLevelShaft(int centerX, int centerZ, int targetY, int startY, boolean blockCenter) {
        for (int x = centerX - 3; x <= centerX + 3; x++) {
            for (int z = centerZ - 3; z <= centerZ + 3; z++) {
                for (int y = targetY - 1; y <= startY + 2; y++) {
                    boolean wall = x == centerX - 3 || x == centerX + 3 || z == centerZ - 3 || z == centerZ + 3;
                    if (wall || y == targetY - 1 || y == startY + 2) {
                        world.setBlock(x, y, z, Blocks.stone);
                    } else if (y >= targetY + 2 && y <= startY + 1) {
                        world.setBlock(x, y, z, Blocks.water);
                    } else {
                        world.setBlock(x, y, z, Blocks.air);
                    }
                }
            }
        }
        if (blockCenter) {
            world.setBlock(centerX, targetY, centerZ, Blocks.stone);
            world.setBlock(centerX, targetY + 1, centerZ, Blocks.stone);
        }
    }

    private void clearSeaLevelShaft(int centerX, int centerZ, int targetY, int startY) {
        for (int x = centerX - 3; x <= centerX + 3; x++) {
            for (int z = centerZ - 3; z <= centerZ + 3; z++) {
                for (int y = targetY - 1; y <= startY + 2; y++) {
                    world.setBlock(x, y, z, Blocks.air);
                }
            }
        }
    }

    private void testTargetPathBeyondStepLimit() {
        int y = 65;
        for (int x = 23; x <= 39; x++) {
            for (int z = 19; z <= 25; z++) {
                world.setBlock(x, y - 1, z, Blocks.stone);
                world.setBlock(x, y, z, Blocks.stone);
                world.setBlock(x, y + 1, z, Blocks.stone);
                world.setBlock(x, y + 2, z, Blocks.stone);
            }
        }
        for (int x = 24; x <= 38; x++) {
            carveSwimCell(x, y, 20);
            carveSwimCell(x, y, 22);
            carveSwimCell(x, y, 24);
        }
        carveSwimCell(38, y, 21);
        carveSwimCell(24, y, 23);

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(24.5D, y, 20.5D);
        require(probe.handleWaterMovement(), "target path probe overlaps water");
        require(probe.isInWater(), "target path probe starts in the water tunnel");
        PathEntity path = probe.getNavigator()
            .getPathToXYZ(38.5D, y, 24.5D);
        require(path != null, "target path longer than 24 steps remains reachable");
        require(
            path.getCurrentPathLength() > 24,
            "target path search no longer truncates at 24 steps; length=" + path.getCurrentPathLength());
        require(
            path.getFinalPathPoint().xCoord == 38 && path.getFinalPathPoint().yCoord == y
                && path.getFinalPathPoint().zCoord == 24,
            "long target path reaches the corridor end");
        System.out.println(
            "MAID_SWIM_TARGET_PATH_PASS steps=" + path.getCurrentPathLength()
                + " range="
                + probe.getNavigator()
                    .getPathSearchRange());

        for (int x = 23; x <= 39; x++) {
            for (int z = 19; z <= 25; z++) {
                for (int blockY = y - 1; blockY <= y + 2; blockY++) {
                    world.setBlock(x, blockY, z, Blocks.air);
                }
            }
        }
    }

    private void testSurfaceMalusTieBreak() {
        int startX = 44;
        int targetX = 46;
        int y = 80;
        int centerZ = 44;
        for (int x = startX - 1; x <= targetX + 1; x++) {
            for (int z = centerZ - 5; z <= centerZ + 5; z++) {
                // Leaves collide, but have the distinct LEAVES raw type instead of BLOCKED.
                // They isolate this fixture from the independent WATER_BORDER cost.
                world.setBlock(x, y - 1, z, Blocks.leaves);
                world.setBlock(x, y, z, Blocks.water);
                world.setBlock(x, y + 1, z, Blocks.air);
                world.setBlock(x, y + 2, z, Blocks.air);
                world.setBlock(x, y + 3, z, Blocks.leaves);
            }
        }
        // Both candidates have four axis-aligned steps. The water above the central obstacle keeps
        // the upper crossing WATER rather than air on solid support (which would cost WALKABLE=6).
        world.setBlock(startX + 1, y, centerZ, Blocks.leaves);
        world.setBlock(startX + 1, y + 1, centerZ, Blocks.water);

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(startX + 0.5D, y, centerZ + 0.5D);
        require(probe.handleWaterMovement() && probe.isInWater(), "surface malus probe starts submerged");

        // Measure the upper route with every submerged side exit sealed. Each of its dry nodes is
        // directly above water, so none can pick up WALKABLE. No raw BLOCKED block borders the water.
        for (int x = startX - 1; x <= targetX + 1; x++) {
            for (int z = centerZ - 5; z <= centerZ + 5; z++) {
                if (z != centerZ || x != startX && x != targetX) world.setBlock(x, y, z, Blocks.leaves);
            }
        }
        // A closed bottom trapdoor blocks the lower cell without allowing a direct water-to-water
        // step onto the upper crossing. This keeps the explicit surface-exit cost isolated.
        world.setBlock(startX + 1, y, centerZ, Blocks.trapdoor, 0, 2);
        PathEntity surfaceOnly = probe.getNavigator()
            .getPathToXYZ(targetX + 0.5D, y, centerZ + 0.5D);
        require(
            surfaceOnly != null && surfaceOnly.getCurrentPathLength() == 4,
            "isolated surface route has four steps");
        float surfaceTravel = surfaceFixtureTravel(surfaceOnly, startX, y, centerZ);
        float surfaceCost = swimmingPathCost(surfaceOnly, startX, y, centerZ, targetX, y, centerZ);
        require(surfaceTravel == 4.0F && surfaceCost == 5.0F, "surface route costs four travel plus one entry malus");
        float actualSurfaceCost = surfaceFixtureProductionCost(probe, targetX, y, centerZ);
        require(
            actualSurfaceCost == surfaceCost,
            "actual surface accumulator=" + actualSurfaceCost + " expected=" + surfaceCost);

        for (int x = startX - 1; x <= targetX + 1; x++) {
            for (int z = centerZ - 5; z <= centerZ + 5; z++) {
                world.setBlock(x, y, z, x == startX + 1 && z == centerZ ? Blocks.leaves : Blocks.water);
                world.setBlock(x, y + 2, z, Blocks.leaves);
            }
        }
        world.setBlock(startX + 1, y, centerZ, Blocks.trapdoor, 0, 2);
        PathEntity submergedOnly = probe.getNavigator()
            .getPathToXYZ(targetX + 0.5D, y, centerZ + 0.5D);
        require(
            submergedOnly != null && minimumPathY(submergedOnly) == y && maximumPathY(submergedOnly) == y,
            "lower ceiling isolates the submerged route");
        float submergedTravel = surfaceFixtureTravel(submergedOnly, startX, y, centerZ);
        float submergedCost = swimmingPathCost(submergedOnly, startX, y, centerZ, targetX, y, centerZ);
        require(
            submergedTravel == surfaceTravel && submergedCost == 4.0F,
            "submerged route has equal geometric travel and no surface entry malus");
        require(
            surfaceFixtureProductionCost(probe, targetX, y, centerZ) == submergedCost,
            "the actual submerged search accumulator has no additional terrain or surface malus");
        for (int x = startX - 1; x <= targetX + 1; x++) {
            for (int z = centerZ - 5; z <= centerZ + 5; z++) world.setBlock(x, y + 2, z, Blocks.air);
        }
        PathEntity path = probe.getNavigator()
            .getPathToXYZ(targetX + 0.5D, y, centerZ + 0.5D);
        require(path != null, "equal-cost surface and underwater routes are reachable");
        require(
            path.getFinalPathPoint().xCoord == targetX && path.getFinalPathPoint().yCoord == y
                && path.getFinalPathPoint().zCoord == centerZ,
            "surface malus route reaches the exact water target");
        StringBuilder route = new StringBuilder();
        for (int i = 0; i < path.getCurrentPathLength(); i++) {
            if (i > 0) route.append(';');
            PathPoint point = path.getPathPointFromIndex(i);
            route.append(point.xCoord)
                .append(',')
                .append(point.yCoord)
                .append(',')
                .append(point.zCoord);
        }
        System.out.println(
            "MAID_SWIM_SURFACE_MALUS_PASS steps=" + path.getCurrentPathLength()
                + " minY="
                + minimumPathY(path)
                + " surfaceTravel="
                + surfaceTravel
                + " submergedTravel="
                + submergedTravel
                + " surfaceCost="
                + surfaceCost
                + " submergedCost="
                + submergedCost
                + " route="
                + route);
        require(
            minimumPathY(path) == y && maximumPathY(path) == y,
            "the equal-cost route avoids rising above the water surface: " + route);
        require(path.getCurrentPathLength() == 4, "the submerged tie route keeps the shortest equal step count");

        for (int x = startX - 1; x <= targetX + 1; x++) {
            for (int z = centerZ - 5; z <= centerZ + 5; z++) {
                for (int blockY = y - 1; blockY <= y + 3; blockY++) {
                    world.setBlock(x, blockY, z, Blocks.air);
                }
            }
        }
    }

    private float surfaceFixtureTravel(PathEntity path, int startX, int startY, int startZ) {
        PathPoint previous = new PathPoint(startX, startY, startZ);
        float travel = 0.0F;
        for (int i = 0; i < path.getCurrentPathLength(); i++) {
            PathPoint point = path.getPathPointFromIndex(i);
            Material feet = world.getBlock(point.xCoord, point.yCoord, point.zCoord)
                .getMaterial();
            require(
                feet == Material.water
                    || feet == Material.air && world.getBlock(point.xCoord, point.yCoord - 1, point.zCoord)
                        .getMaterial() == Material.water,
                "surface fixture never traverses dry air above solid WALKABLE support");
            travel += point.distanceTo(previous);
            previous = point;
        }
        return travel;
    }

    private float surfaceFixtureProductionCost(EntityMaid probe, int goalX, int goalY, int goalZ) {
        try {
            MaidSwimPathFinder finder = new MaidSwimPathFinder(probe);
            Class<?> nodeType = Class.forName(MaidSwimPathFinder.class.getName() + "$Node");
            Method start = MaidSwimPathFinder.class.getDeclaredMethod("targetStart");
            Method search = MaidSwimPathFinder.class
                .getDeclaredMethod("searchTargetPath", nodeType, Set.class, float.class, int.class, float.class);
            start.setAccessible(true);
            search.setAccessible(true);
            Object result = search.invoke(
                finder,
                start.invoke(finder),
                Collections.singleton(new PathPoint(goalX, goalY, goalZ)),
                64.0F,
                0,
                1.0F);
            Method end = result.getClass()
                .getDeclaredMethod("end");
            end.setAccessible(true);
            Field cost = nodeType.getDeclaredField("pathCost");
            cost.setAccessible(true);
            return cost.getFloat(end.invoke(result));
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("read the actual surface fixture search cost", failure);
        }
    }

    private void testBoardingTargetBias() {
        int startX = 44;
        int startY = 80;
        int startZ = 30;
        int wallX = 50;
        int goalX = 56;
        int goalY = 86;

        // This fixture isolates the boarding heuristic. Leaves preserve the wall/roof collision
        // while their raw LEAVES type avoids adding the independent WATER_BORDER malus to either gap.
        for (int x = 40; x <= 60; x++) {
            for (int z = 14; z <= 46; z++) {
                for (int y = 74; y <= 83; y++) {
                    world.setBlock(x, y, z, Blocks.water);
                }
            }
        }
        for (int z = 14; z <= 46; z++) {
            for (int y = 74; y <= 90; y++) {
                world.setBlock(wallX, y, z, Blocks.leaves);
            }
        }
        for (int x = 40; x <= 60; x++) {
            for (int z = 14; z <= 46; z++) {
                world.setBlock(x, 84, z, Blocks.leaves);
            }
        }
        // The shorter crossing descends through the low gap; the longer crossing rises through the upper gap.
        for (int y = 76; y <= 78; y++) world.setBlock(wallX, y, startZ, Blocks.water);
        for (int x = wallX - 1; x <= goalX; x++) carveSwimCell(x, 83, 24);
        for (int z = 24; z <= startZ; z++) carveSwimCell(goalX, 83, z);
        world.setBlock(goalX, 85, startZ, Blocks.water);

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(startX + 0.5D, startY, startZ + 0.5D);
        require(probe.handleWaterMovement() && probe.isInWater(), "boarding probe starts submerged");
        PathEntity landPath = probe.getNavigator()
            .getPathToXYZ(goalX + 0.5D, goalY, startZ + 0.5D);
        require(isSwimPath(landPath), "dry target remains reachable through the upper boarding route");
        PathPoint landEnd = landPath.getFinalPathPoint();
        require(
            landEnd.xCoord == goalX && landEnd.yCoord == goalY && landEnd.zCoord == startZ,
            "dry target path reaches its requested endpoint");
        int landMinimumY = minimumPathY(landPath);
        require(landMinimumY >= startY, "dry target path avoids the shorter downward crossing: " + landMinimumY);

        PathEntity waterPath = probe.getNavigator()
            .getPathToXYZ(goalX + 0.5D, goalY - 1, startZ + 0.5D);
        require(isSwimPath(waterPath), "water target remains reachable with the surface-rise malus");
        PathPoint defaultEnd = waterPath.getFinalPathPoint();
        if (defaultEnd.xCoord != goalX || defaultEnd.yCoord != goalY - 1 || defaultEnd.zCoord != startZ) {
            PathEntity deeper = new MaidSwimPathFinder(probe).findPath(
                Collections.singleton(new BlockPos(goalX, goalY - 1, startZ)),
                probe.getNavigator()
                    .getPathSearchRange(),
                0,
                8.0F);
            PathPoint deeperEnd = deeper.getFinalPathPoint();
            System.out.println(
                "MAID_SWIM_BOARDING_BUDGET defaultEnd=" + defaultEnd.xCoord
                    + ","
                    + defaultEnd.yCoord
                    + ","
                    + defaultEnd.zCoord
                    + " defaultLength="
                    + waterPath.getCurrentPathLength()
                    + " depthEightEnd="
                    + deeperEnd.xCoord
                    + ","
                    + deeperEnd.yCoord
                    + ","
                    + deeperEnd.zCoord
                    + " depthEightLength="
                    + deeper.getCurrentPathLength()
                    + " depthEightReached="
                    + ((MaidSwimPathFinder.SwimPath) deeper).canReach());
        }
        require(
            waterPath.getFinalPathPoint().xCoord == goalX && waterPath.getFinalPathPoint().yCoord == goalY - 1
                && waterPath.getFinalPathPoint().zCoord == startZ,
            "water target path reaches its requested endpoint");
        int waterMinimumY = minimumPathY(waterPath);

        // Measure the competing routes instead of keeping a preference tied to the old unit-step cost.
        for (int y = 76; y <= 78; y++) world.setBlock(wallX, y, startZ, Blocks.leaves);
        probe.getNavigator()
            .clearPathEntity();
        PathEntity upperOnly = probe.getNavigator()
            .getPathToXYZ(goalX + 0.5D, goalY - 1, startZ + 0.5D);
        PathPoint upperEnd = upperOnly == null ? null : upperOnly.getFinalPathPoint();
        float upperCost;
        boolean usedBoardingPrefix = false;
        if (isSwimPath(upperOnly) && upperEnd != null
            && upperEnd.xCoord == goalX
            && upperEnd.yCoord == goalY - 1
            && upperEnd.zCoord == startZ) {
            require(minimumPathY(upperOnly) >= startY, "closed lower gap forces the upper route");
            upperCost = swimmingPathCost(upperOnly, startX, startY, startZ, goalX, goalY - 1, startZ);
        } else {
            // The broad pool can exhaust the upstream-sized search budget and return a partial route.
            // The dry route contains a verified traversable prefix to this target, so it remains a valid candidate.
            upperCost = swimmingPathCost(landPath, startX, startY, startZ, goalX, goalY - 1, startZ);
            usedBoardingPrefix = true;
        }
        for (int y = 76; y <= 78; y++) world.setBlock(wallX, y, startZ, Blocks.water);
        for (int y = 83; y <= 84; y++) world.setBlock(wallX, y, 24, Blocks.leaves);
        probe.getNavigator()
            .clearPathEntity();
        PathEntity lowerOnly = probe.getNavigator()
            .getPathToXYZ(goalX + 0.5D, goalY - 1, startZ + 0.5D);
        require(isSwimPath(lowerOnly), "lower-only water route remains a real SwimPath");
        require(
            lowerOnly.getFinalPathPoint().xCoord == goalX && lowerOnly.getFinalPathPoint().yCoord == goalY - 1
                && lowerOnly.getFinalPathPoint().zCoord == startZ,
            "lower-only water path reaches the same target");
        require(minimumPathY(lowerOnly) < startY, "closed upper gap forces the lower crossing");
        float lowerCost = swimmingPathCost(lowerOnly, startX, startY, startZ, goalX, goalY - 1, startZ);
        for (int y = 83; y <= 84; y++) world.setBlock(wallX, y, 24, Blocks.water);
        float waterCost = swimmingPathCost(waterPath, startX, startY, startZ, goalX, goalY - 1, startZ);
        require(lowerCost < upperCost, "Euclidean travel plus surface malus makes the lower water route cheaper");
        require(
            waterCost <= lowerCost + 0.0001F,
            "both-open water route costs no more than the independently measured lower route");
        System.out.println(
            "MAID_SWIM_BOARDING_BIAS_PASS landMinY=" + landMinimumY
                + " waterMinY="
                + waterMinimumY
                + " waterCost="
                + waterCost
                + " lowerCost="
                + lowerCost
                + " upperCost="
                + upperCost
                + " upperCandidateFromBoardingPrefix="
                + usedBoardingPrefix);

        for (int x = 40; x <= 60; x++) {
            for (int z = 14; z <= 46; z++) {
                for (int y = 74; y <= 90; y++) world.setBlock(x, y, z, Blocks.air);
            }
        }
    }

    private static boolean isSwimPath(PathEntity path) {
        return path != null && "SwimPath".equals(
            path.getClass()
                .getSimpleName());
    }

    private float swimmingPathCost(PathEntity path, int startX, int startY, int startZ, int goalX, int goalY,
        int goalZ) {
        PathPoint previous = new PathPoint(startX, startY, startZ);
        float cost = 0.0F;
        for (int index = 0; index < path.getCurrentPathLength(); index++) {
            PathPoint point = path.getPathPointFromIndex(index);
            int surfaceRise = point.xCoord == previous.xCoord && point.zCoord == previous.zCoord
                && point.yCoord == previous.yCoord + 1
                && world.getBlock(previous.xCoord, previous.yCoord, previous.zCoord)
                    .getMaterial() == Material.water
                && !world.getBlock(previous.xCoord, previous.yCoord + 1, previous.zCoord)
                    .getMaterial()
                    .isLiquid() ? 1 : 0;
            cost = cost + point.distanceTo(previous) + surfaceRise;
            if (point.xCoord == goalX && point.yCoord == goalY && point.zCoord == goalZ) return cost;
            previous = point;
        }
        throw new AssertionError("candidate path has no prefix ending at the shared water target");
    }

    private static int minimumPathY(PathEntity path) {
        int minimum = Integer.MAX_VALUE;
        for (int index = 0; index < path.getCurrentPathLength(); index++) {
            minimum = Math.min(minimum, path.getPathPointFromIndex(index).yCoord);
        }
        return minimum;
    }

    private static int maximumPathY(PathEntity path) {
        int maximum = Integer.MIN_VALUE;
        for (int index = 0; index < path.getCurrentPathLength(); index++) {
            maximum = Math.max(maximum, path.getPathPointFromIndex(index).yCoord);
        }
        return maximum;
    }

    private void testBoardingStartOffset() {
        int x = 68;
        int z = 62;
        for (int y = 78; y <= 96; y++) {
            world.setBlock(x, y, z, Blocks.water);
        }

        EntityMaid probe = new EntityMaid(world);
        probe.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(16.5D);
        probe.setPosition(x + 0.5D, 80.5D, z + 0.5D);
        require(probe.handleWaterMovement() && probe.isInWater(), "fractional boarding probe starts submerged");
        PathEntity path = probe.getNavigator()
            .getPathToXYZ(x + 0.5D, 97, z + 0.5D);
        require(
            path != null && "SwimPath".equals(
                path.getClass()
                    .getSimpleName()),
            "rounded underwater start keeps the sixteen-block dry target within the custom range");
        require(
            path.getFinalPathPoint().xCoord == x && path.getFinalPathPoint().yCoord == 97
                && path.getFinalPathPoint().zCoord == z,
            "rounded underwater start reaches the dry endpoint");
        System.out.println("MAID_SWIM_BOARDING_START_PASS startY=80.5 nodeY=81 goalY=97 range=16.5");

        for (int y = 78; y <= 98; y++) world.setBlock(x, y, z, Blocks.air);
    }

    private void testBoardingHorizontalStartOffset() {
        int x = 44;
        int y = 80;
        int z = 62;
        for (int blockX = x - 2; blockX <= x + 2; blockX++) {
            for (int blockZ = z - 2; blockZ <= z + 2; blockZ++) {
                for (int blockY = 74; blockY <= 90; blockY++) {
                    world.setBlock(blockX, blockY, blockZ, Blocks.water);
                }
            }
        }

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(x, y, z);
        require(probe.handleWaterMovement() && probe.isInWater(), "integer horizontal probe starts submerged");
        PathEntity path = probe.getNavigator()
            .getPathToXYZ(x + 1.5D, y, z - 0.5D);
        require(
            path != null && "SwimPath".equals(
                path.getClass()
                    .getSimpleName()),
            "bounding-box horizontal start reaches a target in the entity center cells");
        require(
            path.getCurrentPathLength() == 2 && path.getFinalPathPoint().xCoord == x + 1
                && path.getFinalPathPoint().yCoord == y
                && path.getFinalPathPoint().zCoord == z - 1,
            "horizontal start offset reaches a two-node cardinal target from minX/minZ");
        System.out.println("MAID_SWIM_BOARDING_START_XZ_PASS start=43,80,61 goal=45,80,61 steps=2");

        for (int blockX = x - 2; blockX <= x + 2; blockX++) {
            for (int blockZ = z - 2; blockZ <= z + 2; blockZ++) {
                for (int blockY = 74; blockY <= 90; blockY++) {
                    world.setBlock(blockX, blockY, blockZ, Blocks.air);
                }
            }
        }
    }

    private void testBoardingTargetYOffset() {
        int x = 52;
        int z = 62;
        for (int blockX = x - 1; blockX <= x + 1; blockX++) {
            for (int blockZ = z - 1; blockZ <= z + 1; blockZ++) {
                for (int blockY = 78; blockY <= 85; blockY++) {
                    world.setBlock(blockX, blockY, blockZ, Blocks.water);
                }
            }
        }

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(x + 0.5D, 80.0D, z + 0.5D);
        require(probe.handleWaterMovement() && probe.isInWater(), "fractional target probe starts submerged");
        PathEntity path = probe.getNavigator()
            .getPathToXYZ(x + 0.5D, 80.5D, z + 0.5D);
        require(
            path != null && "SwimPath".equals(
                path.getClass()
                    .getSimpleName()),
            "fractional target Y remains reachable through water navigation");
        require(
            path.getFinalPathPoint().xCoord == x && path.getFinalPathPoint().yCoord == 81
                && path.getFinalPathPoint().zCoord == z,
            "target Y uses the upstream half-block offset");
        System.out.println("MAID_SWIM_BOARDING_TARGET_Y_PASS requestY=80.5 targetY=81");

        for (int blockX = x - 1; blockX <= x + 1; blockX++) {
            for (int blockZ = z - 1; blockZ <= z + 1; blockZ++) {
                for (int blockY = 78; blockY <= 85; blockY++) {
                    world.setBlock(blockX, blockY, blockZ, Blocks.air);
                }
            }
        }
    }

    private void testBoardingDiagonalTarget() {
        int x = 44;
        int y = 80;
        int z = 62;
        for (int blockX = x - 2; blockX <= x + 2; blockX++) {
            for (int blockZ = z - 2; blockZ <= z + 2; blockZ++) {
                for (int blockY = 74; blockY <= 90; blockY++) {
                    world.setBlock(blockX, blockY, blockZ, Blocks.water);
                }
            }
        }

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(x, y, z);
        require(probe.handleWaterMovement() && probe.isInWater(), "diagonal target probe starts submerged");
        PathEntity path = probe.getNavigator()
            .getPathToXYZ(x + 0.5D, y, z + 0.5D);
        require(
            path != null && "SwimPath".equals(
                path.getClass()
                    .getSimpleName()),
            "ordinary water target accepts a horizontal diagonal neighbor");
        require(
            path.getCurrentPathLength() == 1 && path.getFinalPathPoint().xCoord == x
                && path.getFinalPathPoint().yCoord == y
                && path.getFinalPathPoint().zCoord == z,
            "horizontal diagonal target is reached in one node");
        System.out.println(
            "MAID_SWIM_DIAGONAL_TARGET_PASS start=" + (x - 1)
                + ","
                + y
                + ","
                + (z - 1)
                + " goal="
                + x
                + ","
                + y
                + ","
                + z
                + " steps="
                + path.getCurrentPathLength());

        for (int blockX = x - 2; blockX <= x + 2; blockX++) {
            for (int blockZ = z - 2; blockZ <= z + 2; blockZ++) {
                for (int blockY = 74; blockY <= 90; blockY++) {
                    world.setBlock(blockX, blockY, blockZ, Blocks.air);
                }
            }
        }
    }

    private void carveSwimCell(int x, int y, int z) {
        world.setBlock(x, y, z, Blocks.water);
        world.setBlock(x, y + 1, z, Blocks.water);
    }

    private void testLongAirRoute() {
        for (int x = 26; x <= 40; x++) {
            for (int z = 40; z <= 50; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                for (int y = 80; y <= 82; y++) world.setBlock(x, y, z, Blocks.stone);
            }
        }
        for (int x = 28; x <= 38; x++) {
            for (int y = 80; y <= 81; y++) {
                world.setBlock(x, y, 42, Blocks.water);
                world.setBlock(x, y, 44, Blocks.water);
                world.setBlock(x, y, 46, Blocks.water);
                world.setBlock(x, y, 48, Blocks.water);
            }
        }
        for (int y = 80; y <= 81; y++) {
            world.setBlock(38, y, 43, Blocks.water);
            world.setBlock(28, y, 45, Blocks.water);
            world.setBlock(38, y, 47, Blocks.water);
            world.setBlock(27, y, 48, Blocks.air);
        }

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(28.5D, 80.0D, 42.5D);
        Deque<Vec3> route = new MaidSwimPathFinder(probe).findAir();
        require(route.size() > 24, "upstream air search must keep a winding route longer than 24 steps");
        Vec3 end = route.getLast();
        require(end.xCoord < 28.0D && end.zCoord > 47.0D, "long route ends at the only air exit");
        for (int x = 26; x <= 40; x++) {
            for (int z = 40; z <= 50; z++) {
                for (int y = 79; y <= 82; y++) world.setBlock(x, y, z, Blocks.air);
            }
        }
    }

    private void testHorizontalAndVerticalRange() {
        for (int x = 31; x <= 45; x++) {
            for (int z = 52; z <= 54; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                for (int y = 80; y <= 94; y++) world.setBlock(x, y, z, Blocks.stone);
            }
        }
        for (int x = 32; x <= 44; x++) {
            world.setBlock(x, 80, 53, Blocks.water);
            world.setBlock(x, 81, 53, Blocks.water);
        }
        for (int y = 82; y <= 92; y++) world.setBlock(44, y, 53, Blocks.water);
        world.setBlock(44, 93, 53, Blocks.air);
        world.setBlock(44, 94, 53, Blocks.air);

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(32.5D, 80.0D, 53.5D);
        Deque<Vec3> route = new MaidSwimPathFinder(probe).findAir();
        require(route.size() == 24, "air search accepts horizontal 12 plus vertical 12 inside the upstream cylinder");
        Vec3 end = route.getLast();
        require(
            end.xCoord > 43.0D && end.yCoord == 92.0D && end.zCoord == 53.5D,
            "cylinder-range route reaches the upper air exit");
        for (int x = 31; x <= 45; x++) {
            for (int z = 52; z <= 54; z++) {
                for (int y = 79; y <= 94; y++) world.setBlock(x, y, z, Blocks.air);
            }
        }
    }

    private void testSearchBeyondVisitCutoff() {
        for (int x = 17; x <= 47; x++) {
            for (int z = 17; z <= 47; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                world.setBlock(x, 91, z, Blocks.stone);
                boolean wall = x == 17 || x == 47 || z == 17 || z == 47;
                for (int y = 80; y <= 90; y++) world.setBlock(x, y, z, wall ? Blocks.stone : Blocks.water);
            }
        }
        world.setBlock(43, 91, 32, Blocks.air);
        world.setBlock(43, 92, 32, Blocks.air);

        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(32.5D, 80.0D, 32.5D);
        Deque<Vec3> route = new MaidSwimPathFinder(probe).findAir();
        require(route.size() == 21, "reachability search continues past 1024 visited water cells");
        Vec3 end = route.getLast();
        require(
            end.xCoord == 43.5D && end.yCoord == 90.0D,
            "uncapped search reaches the only upper air cell at squared distance 221");

        for (int x = 17; x <= 47; x++) {
            for (int z = 17; z <= 47; z++) {
                for (int y = 79; y <= 93; y++) world.setBlock(x, y, z, Blocks.air);
            }
        }
    }

    private void buildPool() {
        for (int x = 24; x <= 40; x++) {
            for (int z = 24; z <= 38; z++) {
                world.setBlock(x, WATER_MIN_Y - 1, z, Blocks.stone);
            }
        }

        for (int x = 27; x <= 34; x++) {
            for (int z = 27; z <= 35; z++) {
                for (int y = WATER_MIN_Y; y <= WATER_MAX_Y; y++) {
                    world.setBlock(x, y, z, Blocks.water);
                }
            }
        }

        for (int y = WATER_MIN_Y; y <= WATER_MAX_Y; y++) {
            for (int z = 26; z <= 36; z++) {
                world.setBlock(26, y, z, Blocks.stone);
                if (z != 35) {
                    world.setBlock(35, y, z, Blocks.stone);
                }
            }
            for (int x = 26; x <= 35; x++) {
                world.setBlock(x, y, 26, Blocks.stone);
                world.setBlock(x, y, 36, Blocks.stone);
            }
            for (int z = 27; z <= 35; z++) {
                if (z != 34) {
                    world.setBlock(31, y, z, Blocks.stone);
                }
            }
            world.setBlock(35, y, 35, Blocks.water);
            for (int x = 36; x <= 38; x++) {
                world.setBlock(x, y, 34, Blocks.stone);
                world.setBlock(x, y, 36, Blocks.stone);
                world.setBlock(x, y, 35, Blocks.water);
            }
        }

        for (int x = 26; x <= 35; x++) {
            for (int z = 26; z <= 36; z++) {
                world.setBlock(x, CEILING_Y, z, Blocks.stone);
            }
        }
        for (int x = 36; x <= 38; x++) {
            for (int z = 34; z <= 36; z++) {
                world.setBlock(x, CEILING_Y, z, Blocks.stone);
            }
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            serverTicks++;
            if (!started) {
                if (serverTicks == START_TICK) {
                    setup();
                }
                return;
            }

            scenarioTicks++;
            breathNutrition.tick();
            checkHomeBreathEscape();
            checkBreathItemRefill();
            checkProtectedDrinkers();
            checkAirExitEscape();
            require(maid.isEntityAlive(), "maid died during water escape");
            require(maid.getHealth() >= startingHealth, "maid lost health during water escape");
            minimumAir = Math.min(minimumAir, maid.getAir());
            if (maid.getAir() == 300 && !maid.isInsideOfMaterial(Material.water) && airExitWorldFinished) {
                require(homeEscaped, "home-mode maid also reached local air");
                require(breathItemFinished, "refilled drinker completed its potion");
                require(breathNutrition.isDone(), "breath nutrition and delayed particle scenarios completed");
                require(
                    protectedDrinksFinished[0] && protectedDrinksFinished[1],
                    "both protected drinkers completed normally");
                require(minimumAir > -20, "maid must reach air before drowning damage minAir=" + minimumAir);
                require(maid.posX >= 39.0D, "maid must reach the offset east exit x=" + maid.posX);
                require(Math.abs(maid.posZ - 35.0D) < 1.5D, "maid must use the east exit z=" + maid.posZ);
                long seed = Long.getLong("tlm.swim.seed", 0L);
                System.out.println(
                    "MAID_SWIM_PASS seed=" + seed
                        + " ticks="
                        + scenarioTicks
                        + " minAir="
                        + minimumAir
                        + " x="
                        + maid.posX
                        + " z="
                        + maid.posZ
                        + " health="
                        + maid.getHealth());
                Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                cleanupHomeBreath();
                ForgeChunkManager.releaseTicket(chunkTicket);
                done = true;
                MinecraftServer.getServer()
                    .initiateShutdown();
                return;
            }
            require(
                scenarioTicks < TIMEOUT_TICKS,
                "water escape timeout pos=" + maid.posX
                    + ","
                    + maid.posY
                    + ","
                    + maid.posZ
                    + " air="
                    + maid.getAir()
                    + " minAir="
                    + minimumAir);
        } catch (Throwable failure) {
            System.out.println("MAID_SWIM_FAIL tick=" + scenarioTicks);
            failure.printStackTrace();
            cleanupHomeBreath();
            if (chunkTicket != null) {
                ForgeChunkManager.releaseTicket(chunkTicket);
            }
            done = true;
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean result, String label) {
        if (!result) {
            throw new AssertionError(label);
        }
    }
}
