package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IBackpackData;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.compat.battlegear.BattlegearShieldCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidPlaceTorch;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskNormalFarm;
import com.github.tartaricacid.touhoulittlemaid.task.TaskTorch;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.netty.buffer.Unpooled;

/** MIT. Real command dispatch and WorldServer entity updates without replacing the maid or navigation. */
@Mod(
    modid = "tlm_no_ai_smoke",
    name = "Maid No AI smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid;required-after:battlegear2")
public final class MaidNoAiSmoke {

    private static final String BACKPACK = "no_ai_smoke_backpack";
    private int serverTicks;
    private int sensorTicks;
    private int nativeUpdates;
    private boolean done;
    private WorldServer world;
    private CapturingSender sender;
    private final List<Entity> fixtures = new ArrayList<Entity>();

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        BackpackManager.add(new IMaidBackpack() {

            @Override
            public String getId() {
                return BACKPACK;
            }

            @Override
            public Item getItem() {
                return null;
            }

            @Override
            public int getAvailableMaxContainerIndex() {
                return MaidInventory.SIZE;
            }

            @Override
            public boolean hasBackpackData() {
                return true;
            }

            @Override
            public IBackpackData getBackpackData(EntityMaid maid) {
                return new CountingBackpack();
            }
        });
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++serverTicks < 40) return;
        try {
            setupWorld();
            commandAndLifecycle();
            physicsAndSwimming();
            passiveShield();
            naturalWork();
            System.out.println(
                "MAID_NO_AI_PASS command=true permission=true pausedGoals=true pausedBrain=true"
                    + " pausedPickup=true passiveBackpack=true resumedFarm=true persistedNBT=true"
                    + " watcherSync=true gravity=true damage=true swimmingStopped=true passiveShield=true nativeUpdates="
                    + nativeUpdates);
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_NO_AI_FAIL " + failure);
            complete("FAIL");
        } finally {
            for (Entity fixture : fixtures) fixture.setDead();
        }
    }

    private void setupWorld() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000L);
        for (int cx = -3; cx <= 9; cx++) for (int cz = -3; cz <= 8; cz++) {
            world.theChunkProviderServer.loadChunk(cx, cz);
        }
        for (int x = 24; x <= 80; x++) for (int z = 26; z <= 47; z++) {
            world.setBlock(x, 79, z, Blocks.stone);
            for (int y = 80; y <= 88; y++) world.setBlockToAir(x, y, z);
        }
        sender = new CapturingSender(world, true);
    }

    private void commandAndLifecycle() throws Exception {
        EntityMaid maid = maid(32.5D, 80.0D, 32.5D);
        maid.setMaidBackpackId(BACKPACK);
        CountingBackpack backpack = (CountingBackpack) maid.getBackpackData();
        maid.setHomeMode(true);
        maid.setTask(TaskNormalFarm.ID);
        world.setBlock(38, 79, 32, Blocks.farmland, 7, 3);
        world.setBlock(38, 80, 32, Blocks.wheat, 7, 3);
        CountingGoal goal = new CountingGoal();
        maid.tasks.addTask(0, goal);
        maid.getBrain()
            .addSensor(1, entity -> sensorTicks++);
        advance(maid, 3);
        require(goal.updates > 0 && sensorTicks > 0, "native goal and Brain extension sensor actually ran");
        require(world.getBlockMetadata(38, 80, 32) == 7, "ripe crop has not yet been reached");
        require(
            maid.getNavigator()
                .tryMoveToXYZ(38.5D, 80.0D, 32.5D, EntityMaid.TASK_SPEED),
            "real native navigation queued before disable");

        CapturingSender denied = new CapturingSender(world, false);
        require(execute(denied, maid, "no_ai true") == 0 && !maid.isNoAi(), "operator permission enforced");
        require(execute(sender, maid, "no_ai true") == 1 && maid.isNoAi(), "registered no_ai command enables flag");
        require(
            hasTranslation(sender.messages, "commands.touhou_little_maid.maid.no_ai.success"),
            "translated success");
        require(
            goal.resets == 1 && maid.getNavigator()
                .noPath(),
            "running goal reset and route cleared immediately");
        int frozenGoalTicks = goal.updates;
        int frozenSensorTicks = sensorTicks;
        int passiveBefore = backpack.ticks;
        double frozenX = maid.posX;
        double frozenZ = maid.posZ;
        EntityItem item = new EntityItem(world, frozenX, 80.0D, frozenZ, new ItemStack(Items.diamond, 3));
        item.delayBeforeCanPickup = 0;
        spawn(item);
        require(execute(sender, maid, "no_ai true") == 1 && goal.resets == 1, "repeating disable is idempotent");
        maid.setFlags(maid.getFlags());
        require(maid.isNoAi(), "ordinary GUI flag updates preserve NoAI bit");
        for (int i = 0; i < 60; i++) {
            maid.getNavigator()
                .tryMoveToXYZ(38.5D, 80.0D, 32.5D, EntityMaid.TASK_SPEED);
            maid.getJumpHelper()
                .setJumping();
            advance(maid, 1);
            require(
                maid.getNavigator()
                    .noPath() && !maid.isJumping,
                "disabled tick discards queued navigation/jump");
        }
        require(goal.updates == frozenGoalTicks && sensorTicks == frozenSensorTicks, "goals and Brain remain stopped");
        require(backpack.ticks > passiveBefore, "upstream passive backpack serverTick continues during NoAI");
        require(!item.isDead && count(maid, Items.diamond) == 0, "active nearby pickup stays stopped");
        require(world.getBlockMetadata(38, 80, 32) == 7, "NoAI cannot harvest ripe crop");
        require(maid.getDistanceSq(frozenX, maid.posY, frozenZ) < 1.0D, "NoAI provides no continued movement steering");

        require(execute(sender, maid, "xp 73") == 1 && maid.getExperience() == 73, "existing XP branch remains usable");
        require(execute(sender, maid, "no_ai invalid") == 0 && maid.isNoAi(), "invalid boolean does not change flag");
        EntityCow cow = new EntityCow(world);
        cow.setPosition(55.5D, 80.0D, 32.5D);
        spawn(cow);
        sender.messages.clear();
        require(execute(sender, "tlm maid " + cow.getEntityId() + " no_ai true") == 1, "wrong type handled");
        require(hasTranslation(sender.messages, "commands.touhou_little_maid.maid.not_maid"), "wrong type feedback");
        sender.messages.clear();
        require(execute(sender, "tlm maid 2147483647 no_ai true") == 1, "missing target handled");
        require(
            hasTranslation(sender.messages, "commands.touhou_little_maid.maid.entity_not_found"),
            "missing feedback");

        NBTTagCompound saved = new NBTTagCompound();
        maid.writeEntityToNBT(saved);
        require(saved.getBoolean("NoAI"), "explicit NoAI save key");
        try (FileOutputStream output = new FileOutputStream("no-ai-state.dat")) {
            CompressedStreamTools.writeCompressed(saved, output);
        }
        NBTTagCompound disk;
        try (FileInputStream input = new FileInputStream("no-ai-state.dat")) {
            disk = CompressedStreamTools.readCompressed(input);
        }
        EntityMaid restored = new EntityMaid(world);
        restored.readEntityFromNBT(disk);
        require(restored.isNoAi() && restored.getExperience() == 73, "disk NBT restores NoAI and XP");
        restored.setNoAi(false);
        NBTTagCompound enabled = new NBTTagCompound();
        restored.writeEntityToNBT(enabled);
        require(!enabled.getBoolean("NoAI"), "enabled state also persists");
        disk.removeTag("NoAI");
        EntityMaid legacy = new EntityMaid(world);
        legacy.readEntityFromNBT(disk);
        require(!legacy.isNoAi(), "old saves default to enabled AI");
        EntityMaid mirror = new EntityMaid(world);
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try {
            maid.getDataWatcher()
                .func_151509_a(packet);
            for (DataWatcher.WatchableObject watched : DataWatcher.readWatchedListFromPacketBuffer(packet)) {
                // Native bulk application is client-only; use the common setter on this server-side mirror.
                mirror.getDataWatcher()
                    .updateObject(watched.getDataValueId(), watched.getObject());
            }
        } finally {
            packet.release();
        }
        require(mirror.isNoAi(), "native watcher packet round trip carries NoAI flag");

        require(execute(sender, maid, "no_ai false") == 1 && !maid.isNoAi(), "registered command restores AI");
        advance(maid, 260);
        require(goal.updates > frozenGoalTicks && sensorTicks > frozenSensorTicks, "native goals and Brain resume");
        require(item.isDead && count(maid, Items.diamond) == 3, "nearby pickup resumes with item count preserved");
        require(
            world.getBlock(38, 80, 32) == Blocks.wheat && world.getBlockMetadata(38, 80, 32) < 7
                && count(maid, Items.wheat) > 0,
            "production farm walks to ripe wheat and harvests after re-enable");
        require(maid.getExperience() == 73, "XP survives NoAI cycle and ordinary work");
        System.out.println("MAID_NO_AI_LIFECYCLE_PASS goalResets=" + goal.resets + " passiveTicks=" + backpack.ticks);
    }

    private void physicsAndSwimming() {
        EntityMaid falling = maid(62.5D, 86.0D, 32.5D);
        require(execute(sender, falling, "no_ai true") == 1, "disable airborne maid");
        advance(falling, 35);
        require(falling.posY < 81.0D && falling.onGround, "ordinary gravity and landing remain active");
        falling.hurtResistantTime = 0;
        float health = falling.getHealth();
        require(
            falling.attackEntityFrom(DamageSource.generic, 1.0F) && falling.getHealth() < health,
            "ordinary damage remains active");

        for (int x = 68; x <= 74; x++) for (int z = 40; z <= 46; z++) {
            for (int y = 80; y <= 84; y++) world.setBlock(x, y, z, Blocks.water, 0, 3);
        }
        EntityMaid swimmer = maid(71.5D, 82.0D, 43.5D);
        require(execute(sender, swimmer, "no_ai true") == 1, "disable submerged maid");
        swimmer.setAir(100);
        for (int i = 0; i < 20; i++) {
            swimmer.getNavigator()
                .tryMoveToXYZ(72.5D, 83.0D, 43.5D, EntityMaid.TASK_SPEED);
            swimmer.getJumpHelper()
                .setJumping();
            advance(swimmer, 1);
            require(
                swimmer.getNavigator()
                    .noPath() && !swimmer.isJumping,
                "NoAI prevents swimming navigation and jump control");
        }
        require(!swimmer.isMaidSwimming() && !swimmer.isUsingItem(), "no swimming pose or automatic breathing item");
        require(
            swimmer.posY <= 82.1D && swimmer.getAir() < 100,
            "no legacy floating AI; physical sinking and oxygen continue");
        System.out.println(
            "MAID_NO_AI_PHYSICS_PASS fallY=" + falling.posY + " swimY=" + swimmer.posY + " air=" + swimmer.getAir());
    }

    private void passiveShield() {
        EntityMaid maid = maid(62.5D, 80.0D, 37.5D);
        require(execute(sender, maid, "no_ai true") == 1, "disable shield fixture maid");
        Item ironShield = GameRegistry.findItem("battlegear2", "shield.iron");
        require(ironShield != null, "actual Battlegear iron shield registered");
        ItemStack shield = new ItemStack(ironShield);
        require(BattlegearShieldCompat.isShield(shield), "actual optional IShield adapter recognized");
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, shield);
        maid.getEntityAttribute(EntityMaid.MAID_PASSIVE_USE_SHIELD_TICK)
            .setBaseValue(8.0D);
        maid.rotationYaw = maid.rotationYawHead = maid.renderYawOffset = 0.0F;
        EntityCow attacker = new EntityCow(world);
        attacker.setPosition(62.5D, 80.0D, 41.5D);
        spawn(attacker);
        EntityArrow arrow = new EntityArrow(world);
        arrow.setPosition(62.5D, 80.0D, 38.5D);
        float health = maid.getHealth();
        require(
            !maid.attackEntityFrom(DamageSource.causeArrowDamage(arrow, attacker), 5.0F),
            "NoAI still blocks first frontal projectile");
        require(
            maid.getHealth() == health && shield.getItemDamage() == 6,
            "real shield absorbs hit and loses durability");
        require(
            maid.isUsingItem() && maid.getUsedItemHand() == MaidInventory.OFF_HAND,
            "passive projectile response raises offhand shield");
        advance(maid, 3);
        require(maid.isUsingItem() && maid.isNoAi(), "NoAI preserves early passive shield ticks");
        advance(maid, 10);
        require(!maid.isUsingItem() && maid.isNoAi(), "passive shield lowers on time while NoAI remains enabled");
        maid.setTask(TaskAttack.ID);
        maid.setAttackTarget(attacker);
        require(
            !maid.getShield()
                .canGuardAgainst(attacker),
            "NoAI disables proactive guarding");
        advance(maid, 5);
        require(!maid.isUsingItem(), "visible combat target does not restart proactive shield use during NoAI");
        maid.setNoAi(false);
        maid.rotationYaw = 0;
        attacker.setCurrentItemOrArmor(0, new ItemStack(Items.iron_axe));
        require(
            maid.getShield()
                .canGuardAgainst(attacker),
            "shield usable before axe");
        require(!maid.attackEntityFrom(DamageSource.causeArrowDamage(arrow, attacker), 4.0F), "raise for melee");
        require(!maid.attackEntityFrom(DamageSource.causeMobDamage(attacker), 4.0F), "block frontal axe strike");
        require(
            !maid.isUsingItem() && !maid.getShield()
                .canGuardAgainst(attacker),
            "axe disables active shield");
        System.out.println("MAID_NO_AI_PASSIVE_SHIELD_PASS blocked=true duration=8 proactiveGuardStopped=true");
    }

    private void naturalWork() throws Exception {
        EntityMaid worker = maid(42.5, 80, 43.5);
        worker.setSchedule(MaidSchedule.ALL);
        worker.setHomeMode(true);
        worker.setPickupEnabled(false);
        worker.setTask(TaskNormalFarm.ID);
        world.setBlock(50, 79, 43, Blocks.farmland, 7, 3);
        world.setBlock(50, 80, 43, Blocks.wheat, 7, 3);
        advance(worker, 1);
        EntityAIMaidFarm farm = goal(worker, EntityAIMaidFarm.class);
        java.lang.reflect.Field deadline = EntityAIMaidFarm.class.getDeclaredField("nextScanTick");
        deadline.setAccessible(true);
        for (int i = 0; i < 20 && deadline.getInt(farm) == 0; i++) advance(worker, 1);
        int selection = deadline.getInt(farm) - 6;
        require(
            selection > 0 && !worker.getNavigator()
                .noPath(),
            "farm selected distant crop");
        worker.getNavigator()
            .clearPathEntity();
        for (int i = 0; i < 24 && deadline.getInt(farm) == selection + 6; i++) advance(worker, 1);
        int retry = deadline.getInt(farm) - 6;
        require(retry >= selection + 6 && retry <= selection + 9, "farm interrupt retry " + selection + "/" + retry);
        for (int i = 0; i < 160 && world.getBlockMetadata(50, 80, 43) == 7; i++) advance(worker, 1);
        int harvest = worker.ticksExisted;
        require(
            count(worker, Items.wheat) > 0 && harvest > retry + 6,
            "farm walked and harvested x=" + worker.posX + " tick=" + harvest);
        for (int i = 0; i < 6 && deadline.getInt(farm) == retry + 6; i++) advance(worker, 1);
        require(deadline.getInt(farm) > harvest + 120, "empty scan follows harvest");
        System.out.println(
            "FARM_TRAVEL_PASS select=" + selection
                + " retry="
                + retry
                + " harvest="
                + harvest
                + " rescan="
                + worker.ticksExisted);
        world.setWorldTime(18000L);
        world.skylightSubtracted = world.calculateSkylightSubtracted(1.0F);
        torchLights(true);
        worker.setTask(TaskTorch.ID);
        for (EntityAITasks.EntityAITaskEntry entry : worker.tasks.taskEntries)
            require(entry.action != farm, "task switch removes farm");
        worker.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Blocks.torch, 4));
        EntityAIMaidPlaceTorch torch = goal(worker, EntityAIMaidPlaceTorch.class);
        deadline = EntityAIMaidPlaceTorch.class.getDeclaredField("nextScanTick");
        deadline.setAccessible(true);
        for (int i = 0; i < 24 && deadline.getInt(torch) == 0; i++) advance(worker, 1);
        int darkScan = deadline.getInt(torch);
        require(darkScan > worker.ticksExisted + 120, "block light delays search");
        torchLights(false);
        require(world.getBlockLightValue_do(50, 80, 43, false) < 9, "lights removed");
        int first = 0;
        for (int i = 0; i < 500 && count(worker, Item.getItemFromBlock(Blocks.torch)) > 2; i++) {
            advance(worker, 1);
            if (first == 0 && count(worker, Item.getItemFromBlock(Blocks.torch)) == 3) first = worker.ticksExisted;
        }
        require(
            first >= darkScan && count(worker, Item.getItemFromBlock(Blocks.torch)) == 2,
            "two torch placements after darkness deadline=" + darkScan + " first=" + first);
        System.out
            .println("TORCH_TRAVEL_PASS deadline=" + darkScan + " first=" + first + " second=" + worker.ticksExisted);
    }

    private void torchLights(boolean lit) {
        for (int x = 30; x <= 70; x += 4) for (int z = 26; z <= 58; z += 4) {
            world.setBlock(x, 82, z, lit ? Blocks.glowstone : Blocks.air);
        }
    }

    private static <T> T goal(EntityMaid maid, Class<T> type) {
        for (EntityAITasks.EntityAITaskEntry entry : maid.tasks.taskEntries)
            if (type.isInstance(entry.action)) return type.cast(entry.action);
        throw new AssertionError("missing " + type.getSimpleName());
    }

    private EntityMaid maid(double x, double y, double z) {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x, y, z);
        maid.onGround = y == 80.0D;
        maid.setTamed(true);
        spawn(maid);
        return maid;
    }

    private void spawn(Entity entity) {
        entity.forceSpawn = true;
        require(
            world.spawnEntityInWorld(entity),
            "real world accepts fixture " + entity.getClass()
                .getSimpleName());
        fixtures.add(entity);
    }

    private void advance(EntityMaid maid, int ticks) {
        for (int i = 0; i < ticks; i++) {
            int previous = maid.ticksExisted;
            world.updateEntityWithOptionalForce(maid, true);
            require(maid.ticksExisted > previous && !maid.isDead, "native WorldServer entity update actually ran");
            nativeUpdates++;
        }
    }

    private static int count(EntityMaid maid, Item item) {
        int count = 0;
        for (int slot = 0; slot < maid.getMaidInventory()
            .getSizeInventory(); slot++) {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) count += stack.stackSize;
        }
        return count;
    }

    private static int execute(CapturingSender sender, EntityMaid maid, String suffix) {
        return execute(sender, "tlm maid " + maid.getEntityId() + " " + suffix);
    }

    private static int execute(CapturingSender sender, String command) {
        return MinecraftServer.getServer()
            .getCommandManager()
            .executeCommand(sender, command);
    }

    private static boolean hasTranslation(List<IChatComponent> messages, String key) {
        for (IChatComponent message : messages) {
            if (message instanceof ChatComponentTranslation
                && key.equals(((ChatComponentTranslation) message).getKey())) return true;
        }
        return false;
    }

    private void complete(String result) {
        done = true;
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

    private static final class CountingGoal extends EntityAIBase {

        int updates;
        int resets;

        @Override
        public boolean shouldExecute() {
            return true;
        }

        @Override
        public void updateTask() {
            updates++;
        }

        @Override
        public void resetTask() {
            resets++;
        }
    }

    private static final class CountingBackpack implements IBackpackData {

        int ticks;

        @Override
        public void load(NBTTagCompound tag, EntityMaid maid) {
            ticks = tag.getInteger("Ticks");
        }

        @Override
        public void save(NBTTagCompound tag, EntityMaid maid) {
            tag.setInteger("Ticks", ticks);
        }

        @Override
        public void serverTick(EntityMaid maid) {
            ticks++;
        }
    }

    private static final class CapturingSender implements ICommandSender {

        final World world;
        final boolean permitted;
        final List<IChatComponent> messages = new ArrayList<IChatComponent>();

        CapturingSender(World world, boolean permitted) {
            this.world = world;
            this.permitted = permitted;
        }

        @Override
        public String getCommandSenderName() {
            return "NoAiSmoke";
        }

        @Override
        public IChatComponent func_145748_c_() {
            return new ChatComponentText(getCommandSenderName());
        }

        @Override
        public void addChatMessage(IChatComponent message) {
            messages.add(message);
        }

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return permitted && level <= 2;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(32, 80, 32);
        }

        @Override
        public World getEntityWorld() {
            return world;
        }
    }
}
