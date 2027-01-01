package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidShears;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskShears;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Actual registered shearing goal, native callback contract, hand state and world drops. */
@Mod(
    modid = "tlm_shear_tool_smoke",
    name = "Maid shearing tool contract smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidShearToolSmoke {

    private static final double X = 32.5D;
    private static final double Y = 80.0D;
    private static final double Z = 32.5D;
    private static final String TOOL_MARKER = "ShearToolMarker";
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private final List<Entity> beforeEntities = new ArrayList<Entity>();
    private WorldServer world;
    private EntityMaid maid;
    private EntityAIBase activeGoal;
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
            runCase("marked_main", () -> toolAware(MaidInventory.MAIN_HAND, false, 3, "marked_main"));
            runCase("marked_off", () -> toolAware(MaidInventory.OFF_HAND, false, 2, "marked_off"));
            runCase("last_main", () -> toolAware(MaidInventory.MAIN_HAND, true, 1, "last_main"));
            runCase("last_off", () -> toolAware(MaidInventory.OFF_HAND, true, 3, "last_off"));
            runCase("vanilla_sheep", this::vanillaSheep);
            runCase("vanilla_mooshroom", this::vanillaMooshroom);
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 6 && this.failures.isEmpty(), "six shearing tool cases must pass: " + this.failures);
            System.out
                .println("MAID_SHEAR_TOOL_PASS cases=6 registeredGoal=true memoryInjected=true nativeCallbacks=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void setup() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        require(!this.world.isRemote, "actual WorldServer");
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.setWorldTime(1000L);
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) this.world.theChunkProviderServer.loadChunk(x, z);
        for (int x = 30; x <= 36; x++) for (int z = 30; z <= 35; z++) {
            this.world.setBlock(x, 79, z, Blocks.stone);
            for (int y = 80; y <= 84; y++) this.world.setBlockToAir(x, y, z);
        }
        require(MaidTaskManager.get(TaskShears.ID) instanceof TaskShears, "registered production shears task");
        record(
            "START label=" + System.getProperty("tlm.shear.tool.case", "fixed")
                + " seed="
                + Long.getLong("tlm.shear.tool.seed", 0L)
                + " java="
                + System.getProperty("java.version")
                + " memoryInjected=true directGoal=true schedulerDriven=false");
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        this.beforeEntities.clear();
        for (Object value : this.world.loadedEntityList) this.beforeEntities.add((Entity) value);
        try {
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X, Y, Z);
            this.maid.onGround = true;
            this.maid.setPickupEnabled(false);
            this.maid.getRNG()
                .setSeed(
                    Long.getLong("tlm.shear.tool.seed", 0L)
                        .longValue());
            spawn(this.maid);
            scenario.run();
            record("CASE_PASS " + name);
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            failure.printStackTrace();
            record("CASE_FAIL " + name + " " + failure);
        } finally {
            cleanupCase();
        }
    }

    private void toolAware(int hand, boolean breaking, int fortune, String marker) {
        ItemStack otherHand = new ItemStack(Items.stick, 3);
        int other = hand == MaidInventory.MAIN_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND;
        this.maid.getMaidInventory()
            .setInventorySlotContents(other, otherHand);
        ItemStack tool = new ItemStack(Items.shears);
        tool.addEnchantment(Enchantment.fortune, fortune);
        tool.getTagCompound()
            .setString(TOOL_MARKER, marker);
        int damageBefore = breaking ? tool.getMaxDamage() - 1 : 7;
        tool.setItemDamage(damageBefore);
        this.maid.getMaidInventory()
            .setInventorySlotContents(hand, tool);
        ToolAwareSheep sheep = new ToolAwareSheep(this.world, tool, fortune, marker, damageBefore);
        prepareSheep(sheep, 5);
        execute(sheep);
        require(
            sheep.checkCalls >= 2 && sheep.shearCalls == 1,
            "native tool-aware callback is checked and invoked once");
        require(
            sheep.checkedTool == tool && sheep.actualTool == tool,
            "same actual source-hand instance reaches check and shearing callback");
        require(sheep.actualFortune == fortune && sheep.getSheared(), "Fortune and native sheared state preserved");
        List<EntityItem> wool = newDrops(Item.getItemFromBlock(Blocks.wool));
        int count = 0;
        for (EntityItem item : wool) {
            ItemStack drop = item.getEntityItem();
            require(drop.getItemDamage() == 5 && drop.hasTagCompound(), "native color and callback drop tag retained");
            require(
                marker.equals(
                    drop.getTagCompound()
                        .getString(TOOL_MARKER)),
                "callback derives output from actual tool NBT");
            require(
                drop.getTagCompound()
                    .getInteger("CallbackFortune") == fortune,
                "callback Fortune reaches actual drop");
            require(
                drop.getTagCompound()
                    .getInteger("ToolDamageAtCallback") == damageBefore,
                "tool is intact until callback completes");
            count += drop.stackSize;
        }
        require(count >= 1 && count <= 3, "actual native sheep wool yield spawned into WorldServer");
        checkToolResult(hand, tool, damageBefore, breaking);
        require(
            this.maid.getItemInHand(other) == otherHand && otherHand.stackSize == 3,
            "other hand item is not consumed or replaced");
        record(
            "TOOL_PASS hand=" + hand
                + " breaking="
                + breaking
                + " fortune="
                + fortune
                + " wool="
                + count
                + " sameInstance=true");
    }

    private void vanillaSheep() {
        ItemStack tool = new ItemStack(Items.shears);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, tool);
        EntitySheep sheep = new EntitySheep(this.world);
        prepareSheep(sheep, 4);
        execute(sheep);
        require(sheep.getSheared() && !sheep.isDead, "vanilla sheep remains alive and sheared");
        int count = 0;
        for (EntityItem item : newDrops(Item.getItemFromBlock(Blocks.wool))) {
            require(
                item.getEntityItem()
                    .getItemDamage() == 4,
                "vanilla fleece color retained");
            count += item.getEntityItem().stackSize;
        }
        require(count >= 1 && count <= 3, "vanilla sheep produces real wool drops");
        checkToolResult(MaidInventory.MAIN_HAND, tool, 0, false);
    }

    private void vanillaMooshroom() {
        ItemStack main = new ItemStack(Items.stick, 2);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, main);
        ItemStack tool = new ItemStack(Items.shears);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, tool);
        EntityMooshroom mooshroom = new EntityMooshroom(this.world);
        mooshroom.setPosition(X + 1.5D, Y, Z);
        mooshroom.setGrowingAge(0);
        spawn(mooshroom);
        execute(mooshroom);
        require(mooshroom.isDead, "native mooshroom callback removes original");
        int cows = 0;
        for (Object value : this.world.loadedEntityList) {
            Entity entity = (Entity) value;
            if (!this.beforeEntities.contains(entity) && !entity.isDead && entity.getClass() == EntityCow.class) ++cows;
        }
        require(cows == 1, "native mooshroom callback spawns exactly one real cow");
        int mushrooms = 0;
        for (EntityItem item : newDrops(Item.getItemFromBlock(Blocks.red_mushroom)))
            mushrooms += item.getEntityItem().stackSize;
        require(mushrooms == 5, "native mooshroom returns five actual red mushrooms");
        checkToolResult(MaidInventory.OFF_HAND, tool, 0, false);
        require(
            this.maid.getItemInHand(MaidInventory.MAIN_HAND) == main && main.stackSize == 2,
            "mooshroom offhand action preserves main hand");
    }

    private void prepareSheep(EntitySheep sheep, int color) {
        sheep.setPosition(X + 1.5D, Y, Z);
        sheep.setGrowingAge(0);
        sheep.setSheared(false);
        sheep.setFleeceColor(color);
        sheep.getRNG()
            .setSeed(
                Long.getLong("tlm.shear.tool.seed", 0L)
                    .longValue());
        spawn(sheep);
    }

    private void execute(EntityLivingBase target) {
        require(this.maid.getDistanceSqToEntity(target) < 4, "real target is inside strict shearing reach");
        require(
            this.maid.getEntitySenses()
                .canSee(target),
            "native entity senses see target");
        // Reuse checkShearReachCase's explicit perception boundary; this is not a sensor/scheduler acceptance.
        this.maid.getBrain()
            .setMemory(MaidBrain.NEARBY_LIVING, Collections.<EntityLivingBase>singletonList(target));
        IMaidTask task = MaidTaskManager.get(TaskShears.ID);
        this.activeGoal = task.createTask(this.maid);
        require(
            this.activeGoal instanceof EntityAIMaidShears,
            "registered task creates actual production shearing goal");
        require(this.activeGoal.shouldExecute(), "production goal selects real visible shearable target");
        this.activeGoal.startExecuting();
        require(this.activeGoal.continueExecuting(), "real shearable target remains valid before update");
        this.activeGoal.updateTask();
        require(!this.activeGoal.continueExecuting(), "completed shearing clears production target");
        record(
            "ACTION target=" + target.getClass()
                .getSimpleName() + " swing=" + this.maid.isSwingInProgress + "/" + this.maid.getSwingingHand());
    }

    private void checkToolResult(int hand, ItemStack tool, int damageBefore, boolean breaking) {
        if (breaking) {
            require(
                tool.stackSize == 0 && this.maid.getItemInHand(hand) == null,
                "native last-durability shears break and clear actual source slot");
        } else {
            require(
                this.maid.getItemInHand(hand) == tool && tool.stackSize == 1
                    && tool.getItemDamage() == damageBefore + 1,
                "only actual source shears lose one durability");
        }
        require(
            this.maid.isSwingInProgress && this.maid.getSwingingHand() == hand,
            "successful shearing starts actual matching hand swing");
    }

    private void spawn(Entity entity) {
        entity.forceSpawn = true;
        require(
            this.world.spawnEntityInWorld(entity),
            "real fixture spawn " + entity.getClass()
                .getSimpleName());
        require(
            entity.addedToChunk && this.world.loadedEntityList.contains(entity),
            "fixture belongs to actual chunk and world list");
    }

    private List<EntityItem> newDrops(Item item) {
        List<EntityItem> drops = new ArrayList<EntityItem>();
        for (Object value : this.world.loadedEntityList) {
            Entity entity = (Entity) value;
            if (!entity.isDead && !this.beforeEntities.contains(entity)
                && entity instanceof EntityItem
                && ((EntityItem) entity).getEntityItem()
                    .getItem() == item)
                drops.add((EntityItem) entity);
        }
        return drops;
    }

    private void cleanupCase() {
        if (this.activeGoal != null) this.activeGoal.resetTask();
        this.activeGoal = null;
        if (this.world != null) {
            List<Entity> remove = new ArrayList<Entity>();
            for (Object value : this.world.loadedEntityList) {
                Entity entity = (Entity) value;
                if (!this.beforeEntities.contains(entity)) remove.add(entity);
            }
            for (Entity entity : remove) this.world.removePlayerEntityDangerously(entity);
        }
        this.maid = null;
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_SHEAR_TOOL " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL " + failure);
        }
        try {
            cleanupCase();
            if (failure == null) record("PASS cases=6 registeredGoal=true memoryInjected=true nativeCallbacks=true");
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

    /** Test addon callback, not a replacement for the goal or native shearing/drop implementation. */
    private static final class ToolAwareSheep extends EntitySheep {

        private final ItemStack expectedTool;
        private final int expectedFortune;
        private final String marker;
        private final int expectedDamage;
        private ItemStack checkedTool;
        private ItemStack actualTool;
        private int checkCalls;
        private int shearCalls;
        private int actualFortune;

        private ToolAwareSheep(World world, ItemStack tool, int fortune, String marker, int damage) {
            super(world);
            this.expectedTool = tool;
            this.expectedFortune = fortune;
            this.marker = marker;
            this.expectedDamage = damage;
        }

        @Override
        public boolean isShearable(ItemStack item, IBlockAccess world, int x, int y, int z) {
            ++this.checkCalls;
            this.checkedTool = item;
            require(item == this.expectedTool, "isShearable receives actual source-hand shears");
            return super.isShearable(item, world, x, y, z);
        }

        @Override
        public ArrayList<ItemStack> onSheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
            ++this.shearCalls;
            this.actualTool = item;
            this.actualFortune = fortune;
            System.out.println(
                "MAID_SHEAR_TOOL_CALLBACK marker=" + this.marker
                    + " sameTool="
                    + (item == this.expectedTool)
                    + " actual="
                    + item
                    + " fortune="
                    + fortune);
            require(item == this.expectedTool, "onSheared receives same non-null marked source-hand instance");
            require(
                item.hasTagCompound() && this.marker.equals(
                    item.getTagCompound()
                        .getString(TOOL_MARKER)),
                "onSheared can read actual tool-specific NBT");
            require(item.getItemDamage() == this.expectedDamage, "callback receives tool before its durability charge");
            require(fortune == this.expectedFortune, "callback receives actual source-hand Fortune level");
            require(
                world == this.worldObj && x == MathHelper.floor_double(this.posX)
                    && y == MathHelper.floor_double(this.posY)
                    && z == MathHelper.floor_double(this.posZ),
                "callback world and coordinates are native target values");
            ArrayList<ItemStack> drops = super.onSheared(item, world, x, y, z, fortune);
            for (ItemStack drop : drops) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setString(
                    TOOL_MARKER,
                    item.getTagCompound()
                        .getString(TOOL_MARKER));
                tag.setInteger("CallbackFortune", fortune);
                tag.setInteger("ToolDamageAtCallback", item.getItemDamage());
                drop.setTagCompound(tag);
            }
            return drops;
        }
    }
}
