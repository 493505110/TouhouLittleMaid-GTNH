package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFeedTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFeedOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFeedOwner;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Real optional Et Futurum honey item through the registered owner-feeding task and native onEaten. */
@Mod(
    modid = "tlm_feed_owner_honey_smoke",
    name = "Maid owner honey antidote smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid;after:etfuturum")
public final class MaidFeedOwnerHoneySmoke {

    private static final double X = 32.5D;
    private static final double Y = 80.0D;
    private static final double Z = 32.5D;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer world;
    private TaskFeedOwner task;
    private EntityMaid maid;
    private FakePlayer owner;
    private EntityAIBase goal;
    private Item honey;
    private int ticks;
    private int cases;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            setup();
            if (this.honey != null) {
                runCase("poison_single_main", () -> honeyPoison(MaidInventory.MAIN_HAND, 1, 200));
                runCase("poison_single_off", () -> honeyPoison(MaidInventory.OFF_HAND, 1, 200));
                runCase("poison_stacked_backpack", () -> honeyPoison(MaidInventory.EQUIPMENT_SLOTS, 2, 200));
                runCase("poison_short", () -> honeyPoison(MaidInventory.MAIN_HAND, 1, 20));
                runCase("non_poison_not_food", this::noPoison);
            }
            runCase("milk_regression", this::milk);
            runCase("food_regression", this::food);
            runCase("harmful_food_rejected", this::harmfulFood);
            int expected = this.honey == null ? 3 : 8;
            record("SUMMARY cases=" + this.cases + " expected=" + expected + " failures=" + this.failures.size());
            require(
                this.cases == expected && this.failures.isEmpty(),
                "all actual feeding cases pass: " + this.failures);
            System.out.println(
                "MAID_FEED_OWNER_HONEY_PASS cases=" + expected
                    + " actualEtF="
                    + (this.honey != null)
                    + " nativeOnEaten=true directGoal=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void setup() throws Exception {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        require(!this.world.isRemote, "actual WorldServer");
        this.world.theChunkProviderServer.loadChunk(2, 2);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        require(
            MaidTaskManager.get(TaskFeedOwner.ID) instanceof TaskFeedOwner,
            "registered production owner-feeding task");
        this.task = (TaskFeedOwner) MaidTaskManager.get(TaskFeedOwner.ID);
        boolean expectedEtf = Boolean.getBoolean("tlm.feed.honey.expectedEtF");
        require(
            Loader.isModLoaded("etfuturum") == expectedEtf,
            "actual optional Et Futurum runtime matches selected route");
        this.honey = GameRegistry.findItem("etfuturum", "honey_bottle");
        if (expectedEtf) {
            require(
                this.honey != null && !(this.honey instanceof ItemFood),
                "real enabled honey bottle has old Item rather than ItemFood shape");
            require(
                this.honey.getClass()
                    .getName()
                    .equals("ganymedes01.etfuturum.items.ItemHoneyBottle"),
                "exact real honey implementation");
            URL location = this.honey.getClass()
                .getProtectionDomain()
                .getCodeSource()
                .getLocation();
            if ("jar".equals(location.getProtocol()))
                location = ((JarURLConnection) location.openConnection()).getJarFileURL();
            Path jar = Paths.get(location.toURI())
                .toRealPath();
            require(
                Files.isRegularFile(jar) && jar.getFileName()
                    .toString()
                    .startsWith("etfuturum-"),
                "honey implementation really comes from Et Futurum JAR");
            record(
                "REAL_ETF_HONEY registry=etfuturum:honey_bottle class=" + this.honey.getClass()
                    .getName() + " source=" + jar);
        } else {
            require(this.honey == null, "without Et Futurum no honey substitute is registered");
        }
        record(
            "START label=" + System.getProperty("tlm.feed.honey.case", "fixed")
                + " directGoal=true actualNativeOnEaten=true schedulerDriven=false");
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X, Y, Z);
            this.maid.setPickupEnabled(false);
            this.maid.forceSpawn = true;
            require(this.world.spawnEntityInWorld(this.maid), "actual maid fixture spawn");
            this.owner = new FakePlayer(this.world, new GameProfile(UUID.randomUUID(), "HoneyOwner"));
            this.owner.playerNetServerHandler = new NetHandlerPlayServer(
                MinecraftServer.getServer(),
                new NetworkManager(false),
                this.owner) {

                @Override
                public void sendPacket(Packet packet) {}
            };
            this.owner.setPosition(X + 1.0D, Y, Z);
            this.owner.capabilities.isCreativeMode = false;
            setHunger(20);
            this.owner.forceSpawn = true;
            require(this.world.spawnEntityInWorld(this.owner), "actual owner fixture spawn");
            this.maid.setMaidOwner(this.owner);
            require(this.maid.getOwner() == this.owner, "real owner resolved through world registration");
            scenario.run();
            record("CASE_PASS " + name);
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            failure.printStackTrace();
            record("CASE_FAIL " + name + " " + failure);
        } finally {
            cleanup();
        }
    }

    private void honeyPoison(int slot, int count, int duration) {
        ItemStack bottles = new ItemStack(this.honey, count);
        this.maid.getMaidInventory()
            .setInventorySlotContents(slot, bottles);
        this.owner.addPotionEffect(new PotionEffect(Potion.poison.id, duration));
        this.owner.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 400));
        this.owner.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 400));
        boolean accepted = this.task.isFood(bottles, this.owner);
        IFeedTask.Priority priority = this.task.getPriority(bottles, this.owner);
        record(
            "HONEY_BEFORE accepted=" + accepted
                + " priority="
                + priority
                + " poison="
                + this.owner.isPotionActive(Potion.poison.id)
                + " slot="
                + slot
                + " count="
                + count);
        execute();
        require(
            accepted && priority == IFeedTask.Priority.HIGH,
            "poison makes actual honey an accepted high-priority item");
        require(
            this.task.getPriority(bottles, this.owner) == IFeedTask.Priority.NONE || count == 1,
            "after poison removal stacked honey no longer qualifies");
        require(!this.owner.isPotionActive(Potion.poison.id), "actual Et Futurum onEaten removes poison");
        require(
            this.owner.isPotionActive(Potion.moveSlowdown.id) && this.owner.isPotionActive(Potion.moveSpeed.id),
            "honey preserves unrelated negative and positive effects");
        require(
            this.owner.getFoodStats()
                .getFoodLevel() == 20,
            "real Et Futurum honey does not fabricate nutrition");
        require(countItem(this.maid, this.honey) == count - 1, "exactly one actual honey bottle consumed");
        if (count == 1) {
            require(
                this.maid.getMaidInventory()
                    .getStackInSlot(slot)
                    .getItem() == Items.glass_bottle,
                "last bottle returns native glass bottle to actual maid source slot");
            require(
                countPlayer(Items.glass_bottle) == 0,
                "single-bottle return is not duplicated into player inventory");
        } else {
            require(
                this.maid.getMaidInventory()
                    .getStackInSlot(slot) == bottles && bottles.stackSize == 1,
                "remaining honey stays in original maid slot");
            require(
                countPlayer(Items.glass_bottle) == 1,
                "native stacked-item branch returns one glass bottle into owner inventory");
            require(
                countItem(this.maid, Items.glass_bottle) == 0,
                "stacked-item bottle is not duplicated into maid inventory");
        }
        require(
            this.maid.isSwingInProgress && this.maid.getSwingingHand()
                == (slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND),
            "successful feeding uses real matching hand swing");
    }

    private void noPoison() {
        ItemStack bottle = new ItemStack(this.honey, 2);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, bottle);
        setHunger(4);
        this.owner.setHealth(4);
        this.owner.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 400));
        require(
            !this.task.isFood(bottle, this.owner)
                && this.task.getPriority(bottle, this.owner) == IFeedTask.Priority.NONE,
            "non-poison hungry hurt owner cannot waste non-nutritious honey");
        execute();
        require(
            this.maid.getItemInHand(MaidInventory.MAIN_HAND) == bottle && bottle.stackSize == 2,
            "non-poison refusal preserves original stack");
        require(
            this.owner.getFoodStats()
                .getFoodLevel() == 4 && this.owner.getHealth() == 4
                && this.owner.isPotionActive(Potion.moveSlowdown.id),
            "non-poison refusal preserves actual owner state");
        require(
            !this.maid.isSwingInProgress && countPlayer(Items.glass_bottle) == 0,
            "non-poison refusal performs no feeding animation or container transfer");
    }

    private void milk() {
        ItemStack milk = new ItemStack(Items.milk_bucket);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, milk);
        this.owner.addPotionEffect(new PotionEffect(Potion.poison.id, 200));
        this.owner.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 400));
        require(
            this.task.isFood(milk, this.owner) && this.task.getPriority(milk, this.owner) == IFeedTask.Priority.HIGH,
            "original milk still accepted for harmful curable effect");
        execute();
        require(
            !this.owner.isPotionActive(Potion.poison.id) && !this.owner.isPotionActive(Potion.moveSpeed.id),
            "original milk native cure still clears positive and negative effects");
        require(
            this.maid.getItemInHand(MaidInventory.MAIN_HAND)
                .getItem() == Items.bucket,
            "original milk bucket native container retained");
    }

    private void food() {
        setHunger(10);
        ItemStack bread = new ItemStack(Items.bread, 2);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, bread);
        require(this.task.isFood(bread, this.owner), "ordinary native food remains accepted");
        execute();
        require(
            bread.stackSize == 1 && this.maid.getItemInHand(MaidInventory.OFF_HAND) == bread,
            "ordinary food consumes one from actual source");
        require(
            this.owner.getFoodStats()
                .getFoodLevel() == 15,
            "ordinary food preserves native nutrition");
        require(
            this.maid.isSwingInProgress && this.maid.getSwingingHand() == MaidInventory.OFF_HAND,
            "ordinary food regression preserves offhand swing");
    }

    private void harmfulFood() {
        setHunger(4);
        ItemStack spiderEye = new ItemStack(Items.spider_eye, 2);
        ItemStack rottenFlesh = new ItemStack(Items.rotten_flesh, 2);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, spiderEye);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, rottenFlesh);
        require(
            !this.task.isFood(spiderEye, this.owner) && !this.task.isFood(rottenFlesh, this.owner),
            "actual declared poison and hunger foods are rejected on the dedicated server");
        execute();
        require(spiderEye.stackSize == 2 && rottenFlesh.stackSize == 2, "rejected harmful foods are not consumed");
        require(
            this.owner.getFoodStats()
                .getFoodLevel() == 4 && this.owner.getActivePotionEffects()
                    .isEmpty(),
            "rejected foods preserve actual owner hunger and effects");
        require(!this.maid.isSwingInProgress, "rejected harmful food does not start feeding animation");
    }

    private void setHunger(int level) {
        // FoodStats#setFoodLevel is client-only in 1.7.10; use its common NBT contract.
        NBTTagCompound food = new NBTTagCompound();
        this.owner.getFoodStats()
            .writeNBT(food);
        food.setInteger("foodLevel", level);
        this.owner.getFoodStats()
            .readNBT(food);
    }

    private void execute() {
        this.goal = this.task.createTask(this.maid);
        require(
            this.goal instanceof EntityAIMaidFeedOwner && this.goal.shouldExecute(),
            "registered production feeding goal starts for actual nearby owner");
        this.goal.startExecuting();
        require(this.goal.continueExecuting(), "owner valid immediately before real goal update");
        this.goal.updateTask();
        require(!this.goal.continueExecuting(), "production goal completes one feeding check");
    }

    private int countPlayer(Item item) {
        int total = 0;
        for (ItemStack stack : this.owner.inventory.mainInventory)
            if (stack != null && stack.getItem() == item) total += stack.stackSize;
        return total;
    }

    private static int countItem(EntityMaid maid, Item item) {
        int total = 0;
        for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) total += stack.stackSize;
        }
        return total;
    }

    private void cleanup() {
        if (this.goal != null) this.goal.resetTask();
        this.goal = null;
        if (this.world != null) {
            if (this.owner != null) this.world.removePlayerEntityDangerously(this.owner);
            if (this.maid != null) this.world.removePlayerEntityDangerously(this.maid);
        }
        this.owner = null;
        this.maid = null;
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_FEED_OWNER_HONEY " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL " + failure);
        }
        try {
            cleanup();
            if (failure == null) record("PASS nativeOnEaten=true directGoal=true actualEtF=" + (this.honey != null));
            Files.write(Paths.get("observations.txt"), this.observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable cleanupFailure) {
            cleanupFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private interface Scenario {

        void run() throws Exception;
    }
}
