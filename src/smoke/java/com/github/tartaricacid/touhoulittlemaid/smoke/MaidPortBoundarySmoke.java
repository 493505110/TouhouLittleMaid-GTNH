// MIT. Forge WorldServer boundary checks, run with scripts/maid-port-boundary-smoke.gradle.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.IChestType;
import com.github.tartaricacid.touhoulittlemaid.api.entity.data.TaskDataKey;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidFishedEvent;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBoardGame;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidExtinguish;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHome;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidNavigate;
import com.github.tartaricacid.touhoulittlemaid.entity.data.MaidTaskDataMaps;
import com.github.tartaricacid.touhoulittlemaid.entity.data.TaskDataRegister;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBeaconContainer;
import com.github.tartaricacid.touhoulittlemaid.inventory.chest.ChestManager;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.loot.MaidChestLoot;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessage;
import com.github.tartaricacid.touhoulittlemaid.task.TaskGrass;
import com.github.tartaricacid.touhoulittlemaid.task.TaskNormalFarm;
import com.github.tartaricacid.touhoulittlemaid.task.TaskSnow;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityComputer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.buffer.Unpooled;

@Mod(
    modid = "tlm_port_boundary",
    name = "Port boundary checks",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPortBoundarySmoke {

    private int ticks;
    private int checks;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || ++ticks != 40) return;
        MinecraftServer server = MinecraftServer.getServer();
        try {
            WorldServer world = server.worldServerForDimension(0);
            world.theChunkProviderServer.loadChunk(2, 2);
            checkIdleScans(world);
            checkExtensions(world);
            checkValues(world);
            checkLoot();
            checkTravel(world);
            checkFollowAndDeath(world);
            checkStorageAndRiders(world);
            System.out.println("MAID_PORT_BOUNDARY_PASS checks=" + checks);
            Files.writeString(Path.of("result.txt"), "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            Files.writeString(Path.of("result.txt"), failure.toString());
        } finally {
            server.initiateShutdown();
        }
    }

    private void check(boolean result, String label) {
        if (!result) throw new AssertionError(label);
        checks++;
    }

    private void checkIdleScans(WorldServer world) throws Exception {
        EntityMaid maid = new EntityMaid(world);
        maid.setTamed(true);
        maid.setPosition(36.5, 110, 36.5);
        for (int rate : new int[] { 10, 12 }) {
            var goal = rate == 10 ? new EntityAIMaidBoardGame(maid) : new EntityAIMaidExtinguish(maid);
            var deadline = goal.getClass()
                .getDeclaredField("nextScanTick");
            deadline.setAccessible(true);
            EntityAITasks selector = new EntityAITasks(world.theProfiler);
            selector.addTask(1, goal);
            maid.getRNG()
                .setSeed(44);
            Random expected = new Random(44);
            int next = 0;
            for (int tick = 0; tick < 240; tick++) {
                maid.ticksExisted = tick;
                selector.onUpdateTasks();
                if (tick % 3 == 0 && tick >= next) next = tick + 1 + rate + expected.nextInt(rate);
                check(deadline.getInt(goal) == next, "idle scan rate=" + rate + " tick=" + tick);
            }
        }
        var sense = MaidBrain.class.getDeclaredMethod("senseHostile", boolean.class);
        sense.setAccessible(true);
        EntityCreeper derived = new EntityCreeper(world) {};
        EntityCreeper vanilla = new EntityCreeper(world);
        derived.setPosition(37.5, 110, 36.5);
        vanilla.setPosition(38.5, 110, 36.5);
        maid.ticksExisted = Math.floorMod(-maid.getEntityId(), 20);
        maid.getBrain()
            .setMemory(MaidBrain.NEARBY_LIVING, List.of(derived, vanilla));
        sense.invoke(maid.getBrain(), true);
        check(
            maid.getBrain()
                .getNearestHostile() == vanilla,
            "skip derived creeper");
        vanilla.setPosition(44.5, 110, 36.5);
        sense.invoke(maid.getBrain(), true);
        check(
            maid.getBrain()
                .getNearestHostile() == null,
            "exclude exact eight blocks");
    }

    private void checkExtensions(WorldServer world) throws Exception {
        var constructor = ChestManager.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        ChestManager chests = constructor.newInstance();
        IChestType first = tile -> tile instanceof TileEntityChest;
        IChestType second = tile -> tile instanceof TileEntityChest;
        chests.add(first);
        chests.add(second);
        check(chests.find(new TileEntityChest()) == second, "specialized adapters override generic inventories");
        var maps = new MaidTaskDataMaps();
        int[] writes = { 0 };
        TaskDataKey<Integer> key = new TaskDataKey<>() {

            public String getKey() {
                return "test:counter";
            }

            public NBTTagCompound writeSaveData(Integer value) {
                writes[0]++;
                NBTTagCompound tag = new NBTTagCompound();
                tag.setInteger("n", value);
                return tag;
            }

            public Integer readSaveData(NBTTagCompound tag) {
                return null;
            }
        };
        maps.setData(key, 3);
        check(maps.getOrCreateData(key, null) == 3, "existing value needs no fallback");
        try {
            TaskDataRegister.INSTANCE.register(key);
            throw new AssertionError("registration must be closed");
        } catch (IllegalStateException expected) {
            checks++;
        }
        var maid = new EntityMaid(world);
        maid.setAndSyncData(key, 4);
        maid.setAndSyncData(key, 5);
        check(writes[0] == 2, "two separate sync snapshots");
        check(
            maid.getSyncedTaskData()
                .getCompoundTag(key.getKey())
                .getInteger("n") == 5,
            "latest value");
        var read = MaidTaskDataMaps.class
            .getDeclaredMethod("readEntry", TaskDataKey.class, NBTTagCompound.class, boolean.class);
        read.setAccessible(true);
        var fresh = new MaidTaskDataMaps();
        read.invoke(fresh, key, new NBTTagCompound(), true);
        check(
            fresh.getData(key) == null && fresh.getSyncData()
                .hasNoTags(),
            "null decoded values ignored");
    }

    private void checkValues(WorldServer world) {
        class FairySounds extends EntityFairy {

            FairySounds(WorldServer level) {
                super(level);
            }

            void verify() {
                check("mob.bat.loop".equals(getLivingSound()), "ambient substitute");
                check("mob.bat.hurt".equals(getHurtSound()), "hurt substitute");
                check("mob.bat.death".equals(getDeathSound()), "death substitute");
            }
        }
        new FairySounds(world).verify();
        check(
            ModBlocks.STATUE.stepSound == Block.soundTypeGravel
                && ModBlocks.GARAGE_KIT.stepSound == Block.soundTypeGravel,
            "legacy mud substitute");
        double previous = GeneralConfig.shrineLampMaxStorage;
        try {
            GeneralConfig.shrineLampMaxStorage = 100;
            var beacon = new TileEntityMaidBeacon();
            beacon.restoreStoragePower(120);
            beacon.setStoragePower(130);
            check(beacon.getStoragePower() == 120, "no deposit past reduced capacity");
            beacon.setStoragePower(110);
            check(beacon.getStoragePower() == 110, "withdrawal preserves excess");
            var server = new MaidBeaconContainer(beacon);
            var client = new MaidBeaconContainer(new TileEntityMaidBeacon());
            ICrafting listener = (ICrafting) Proxy.newProxyInstance(
                ICrafting.class.getClassLoader(),
                new Class<?>[] { ICrafting.class },
                (proxy, method, args) -> {
                    if (method.getName()
                        .equals("sendProgressBarUpdate")) {
                        client.updateProgressBar((int) args[1], (short) (int) args[2]);
                    }
                    if (method.getName()
                        .equals("equals")) return proxy == args[0];
                    return null;
                });
            server.addCraftingToCrafters(listener);
            beacon.setStoragePower(109.875F);
            GeneralConfig.shrineLampMaxStorage = 63.75;
            server.detectAndSendChanges();
            check(
                client.power == 109.875F && client.maxStorage == 63.75F
                    && client.hourlyCost == beacon.getEffectCost() * 900,
                "beacon signed short sync after capacity reduction");
            beacon.setStoragePower(Float.NaN);
            check(beacon.getStoragePower() == 0, "finite storage");
            beacon.setPotionIndex(10);
            check(beacon.getPotionIndex() == 4, "bounded potion index");
        } finally {
            GeneralConfig.shrineLampMaxStorage = previous;
        }
        EntityChair chair = new EntityChair(world);
        chair.setMountedHeight(Float.POSITIVE_INFINITY);
        check(chair.getMountedHeight() == 0, "non-finite seat");
        chair.setMountedHeight(3);
        check(chair.getMountedHeight() == 2.5F, "seat ceiling");
        EntityMaid angler = new EntityMaid(world);
        angler.setPosition(39, 110, 39);
        check(world.spawnEntityInWorld(angler), "angler joins");
        var water = Vec3.createVectorHelper(39, 110, 40);
        var stale = new MaidFishingHook(angler, water);
        var current = new MaidFishingHook(angler, water);
        angler.setFishingHook(current);
        check(angler.hasFishingHook(), "current hook");
        stale.onUpdate();
        check(stale.isDead && angler.hasFishingHook(), "invalid old hook cannot replace current cast");
        current.setDead();
        check(!angler.hasFishingHook(), "dead hook ignored");
        angler.setDead();
        var fish = new ItemStack(Items.fish);
        var original = List.of(fish);
        var catchEvent = new MaidFishedEvent(original, -1, new MaidFishingHook(world));
        check(catchEvent.getRodDamage() == 0, "no negative wear");
        catchEvent.getDrops()
            .get(0).stackSize = 2;
        catchEvent.getDrops()
            .clear();
        catchEvent.getDrops()
            .add(new ItemStack(Items.stick));
        check(
            original.size() == 1 && fish.stackSize == 2
                && catchEvent.getDrops()
                    .get(0)
                    .getItem() == Items.stick,
            "independent list with shared stack references");
        var buffer = Unpooled.buffer();
        try {
            new MaidTaskMessage(4, null).toBytes(buffer);
            var message = new MaidTaskMessage();
            message.fromBytes(buffer);
            check(message.entityId == 4 && message.taskId.isEmpty(), "null task packet round trip");
        } finally {
            buffer.release();
        }
        for (int seed = 0; seed < 100; seed++) {
            EntityFairy fairy = new EntityFairy(world);
            fairy.getRNG()
                .setSeed(seed);
            Random random = new Random(seed);
            int type = random.nextInt(18);
            boolean named = random.nextInt(20) == 0;
            boolean baby = random.nextInt(10) == 0;
            fairy.onSpawnWithEgg(null);
            check(
                type == fairy.getFairyType() && named == fairy.getAlwaysRenderNameTag() && baby == fairy.isBabyFairy(),
                "spawn sequence " + seed);
        }
    }

    private void checkLoot() {
        Random random = new Random(42);
        var pool = ChestGenHooks.getItems(ChestGenHooks.STRONGHOLD_LIBRARY, random);
        for (int i = 0; i < 100; i++) {
            InventoryBasic chest = new InventoryBasic("library", false, 1);
            MaidChestLoot.addBonusLoot(random, chest, pool);
            ItemStack board = chest.getStackInSlot(0);
            check(ItemBoardState.getState(board) != null, "board takes only free slot");
            MaidChestLoot.addBonusLoot(random, chest, pool);
            check(chest.getStackInSlot(0) == board, "full chest preserves existing item");
        }
    }

    private void checkStorageAndRiders(WorldServer world) throws Exception {
        EntityTombstone tomb = new EntityTombstone(world);
        for (int i = 0; i < 260; i++) tomb.insertItem(new ItemStack(Items.iron_sword));
        NBTTagCompound saved = new NBTTagCompound();
        tomb.writeToNBT(saved);
        var list = saved.getTagList("TombstoneItems", 10);
        check(list.tagCount() == 260, "expanded tombstone");
        list.getCompoundTagAt(255)
            .setByte("Slot", (byte) 255);
        EntityTombstone loaded = new EntityTombstone(world);
        loaded.readFromNBT(saved);
        NBTTagCompound again = new NBTTagCompound();
        loaded.writeToNBT(again);
        var restored = again.getTagList("TombstoneItems", 10);
        check(
            restored.tagCount() == 260 && restored.getCompoundTagAt(255)
                .getInteger("Slot") == 255
                && restored.getCompoundTagAt(259)
                    .getInteger("Slot") == 259,
            "legacy and expanded slots survive together");

        String owner = java.util.UUID.randomUUID()
            .toString();
        EntityBroom broom = new EntityBroom(world, 36.5, 90, 36.5);
        broom.setOwner(owner);
        NBTTagCompound tag = new NBTTagCompound();
        broom.writeToNBT(tag);
        EntityBroom restoredBroom = new EntityBroom(world);
        restoredBroom.readFromNBT(tag);
        check(world.spawnEntityInWorld(restoredBroom), "loaded broom");
        restoredBroom.motionX = 0.1;
        restoredBroom.onUpdate();
        check(
            Math.abs(restoredBroom.motionY + 0.04) < 0.0001 && Math.abs(restoredBroom.motionX - 0.09) < 0.0001,
            "unassisted glide");
        EntityMaid[] candidates = { new EntityMaid(world), new EntityMaid(world) };
        for (EntityMaid maid : candidates) {
            maid.setPosition(restoredBroom.posX, restoredBroom.posY, restoredBroom.posZ);
            maid.func_152115_b(owner);
            maid.setTamed(true);
            check(world.spawnEntityInWorld(maid), "owned rider");
        }
        restoredBroom.onUpdate();
        EntityMaid rider = restoredBroom.getMaidPassenger();
        check(
            rider != null && (candidates[0].ridingEntity == null) != (candidates[1].ridingEntity == null),
            "one auxiliary seat after reload");
        restoredBroom.onUpdate();
        check(restoredBroom.getMaidPassenger() == rider, "seat remains stable");
    }

    private EntityCow protectedCow;

    @SubscribeEvent
    public void cancelDeath(LivingDeathEvent event) {
        if (event.entityLiving == protectedCow) event.setCanceled(true);
    }

    private void checkFollowAndDeath(WorldServer world) throws Exception {
        EntityCow target = new EntityCow(world);
        target.setPosition(32, 120, 40);
        int[] attempts = { 0 };
        EntityMaid follower = new EntityMaid(world) {

            @Override
            public EntityLivingBase getOwner() {
                return target;
            }

            @Override
            public boolean teleportToOwner(EntityLivingBase owner) {
                attempts[0]++;
                return super.teleportToOwner(owner);
            }
        };
        int radius = GeneralConfig.maidNonHomeRange;
        var follow = new EntityAIMaidFollowOwner(follower);
        for (double distance : new double[] { radius - 2.01, radius - 2, radius + 1.99, radius + 2 }) {
            follower.setPosition(32 + distance, 120, 40);
            boolean start = follow.shouldExecute();
            check(start == (distance >= radius - 2), "follow start " + distance);
            if (start) {
                follower.getNavigator()
                    .setPath(new PathEntity(new PathPoint[] { new PathPoint(33, 120, 40) }), 1);
                follow.updateTask();
                check(attempts[0] == (distance >= radius + 2 ? 1 : 0), "follow attempt " + distance);
            }
        }
        check(
            follower.getNavigator()
                .noPath() && follower.posX == 32 + radius + 2,
            "failed teleport clears path");
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(40.5, 120, 40.5);
        var home = new EntityAIMaidHome(maid);
        var choose = EntityAIMaidHome.class
            .getDeclaredMethod("choose", net.minecraft.tileentity.TileEntity.class, int.class, int.class, int.class);
        choose.setAccessible(true);
        for (var seat : List.of(new TileEntityMaidBed(), new TileEntityComputer())) {
            seat.xCoord = 42;
            seat.yCoord = 120;
            seat.zCoord = 40;
            maid.setPosition(40.5, 120, 40.5);
            check(!(boolean) choose.invoke(home, seat, 42, 120, 40), "two horizontal blocks at floor height");
            maid.setPosition(40.5, 120.5, 40.5);
            check(!(boolean) choose.invoke(home, seat, 42, 120, 40), "exactly two blocks from center");
            maid.setPosition(40.51, 120.5, 40.5);
            check((boolean) choose.invoke(home, seat, 42, 120, 40), "inside center radius");
            maid.setPosition(40.51, 120, 40.5);
            check(!(boolean) choose.invoke(home, seat, 42, 120, 40), "vertical offset counts");
        }
        var source = DamageSource.causeMobDamage(maid);
        protectedCow = target;
        MinecraftForge.EVENT_BUS.register(this);
        try {
            target.onDeath(source);
            NBTTagCompound tag = new NBTTagCompound();
            maid.writeEntityToNBT(tag);
            check(
                tag.getCompoundTag("KillRecord")
                    .getInteger("TotalCount") == 0,
                "cancelled death");
            protectedCow = null;
            target.onDeath(source);
            maid.writeEntityToNBT(tag);
            check(
                tag.getCompoundTag("KillRecord")
                    .getInteger("TotalCount") == 1,
                "accepted death");
            var legacy = tag.getCompoundTag("KillRecord");
            legacy.removeTag("TotalCount");
            legacy.setInteger("KillRecord", 17);
            maid.readEntityFromNBT(tag);
            maid.writeEntityToNBT(tag);
            check(
                tag.getCompoundTag("KillRecord")
                    .getInteger("TotalCount") == 17,
                "legacy kill total");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(this);
        }
    }

    private void checkTravel(WorldServer world) throws Exception {
        EntityMaid maid = new EntityMaid(world);
        EntityMaid owner = new EntityMaid(world);
        owner.setPosition(40, 80, 40);
        maid.setPosition(32, 80, 40);
        var teleport = EntityMaid.class
            .getDeclaredMethod("maybeTeleportTo", EntityLivingBase.class, int.class, int.class, int.class);
        teleport.setAccessible(true);
        world.setBlock(43, 79, 40, Blocks.water);
        world.setBlock(43, 80, 40, Blocks.water);
        check(!(boolean) teleport.invoke(maid, owner, 43, 80, 40), "deep water has no support");
        world.setBlock(43, 79, 40, Blocks.stone);
        world.setBlock(43, 80, 40, Blocks.stone);
        check(!(boolean) teleport.invoke(maid, owner, 43, 80, 40), "occupied destination");
        world.setBlock(43, 80, 40, Blocks.tallgrass);
        maid.setAttackTarget(owner);
        check(
            (boolean) teleport.invoke(maid, owner, 43, 80, 40) && maid.getAttackTarget() == null,
            "replaceable destination clears target");
        var open = MaidNavigate.class.getDeclaredMethod("tryOpen", PathPoint.class);
        var close = MaidNavigate.class.getDeclaredMethod("closePassedDoors");
        open.setAccessible(true);
        close.setAccessible(true);
        maid.setOpenFenceGate(true);
        var nav = maid.getNavigator();
        PathPoint gate = new PathPoint(43, 80, 40);
        world.setBlock(43, 80, 40, Blocks.fence_gate, 4, 2);
        open.invoke(nav, gate);
        close.invoke(nav);
        check((world.getBlockMetadata(43, 80, 40) & 4) != 0, "preopened gate remains open");
        world.setBlockMetadataWithNotify(43, 80, 40, 0, 2);
        open.invoke(nav, gate);
        check((world.getBlockMetadata(43, 80, 40) & 4) != 0, "gate opened");
        maid.setPosition(46, 80, 40);
        close.invoke(nav);
        check((world.getBlockMetadata(43, 80, 40) & 4) == 0, "after path end");
        for (int mode = 0; mode < 4; mode++) {
            maid.setPosition(43.5, 80, 40.5);
            world.setBlockMetadataWithNotify(43, 80, 40, 0, 2);
            open.invoke(nav, gate);
            maid.setPosition(mode == 0 ? 53 : 46, 80, 40);
            if (mode == 1) world.setBlock(42, 80, 40, Blocks.redstone_block, 0, 2);
            if (mode == 2) {
                owner.setPosition(43.5, 80, 40.5);
                check(world.spawnEntityInWorld(owner), "occupant");
            }
            if (mode == 3) {
                owner.setPosition(42, 80, 40.5);
                owner.getNavigator()
                    .setPath(new PathEntity(new PathPoint[] { gate }), 1);
            }
            close.invoke(nav);
            check((world.getBlockMetadata(43, 80, 40) & 4) != 0, "hold gate " + mode);
            world.setBlock(42, 80, 40, Blocks.air, 0, 2);
            owner.setPosition(42, 82, 40.5);
            owner.getNavigator()
                .setPath(new PathEntity(new PathPoint[] { new PathPoint(45, 82, 40) }), 1);
            maid.setPosition(46, 80, 40);
            close.invoke(nav);
            check(((world.getBlockMetadata(43, 80, 40) & 4) != 0) == (mode < 2), "forget or retry " + mode);
        }
        var reach = EntityAIMaidFarm.class
            .getDeclaredMethod("isWithinReach", int.class, int.class, int.class, double.class);
        var path = EntityAIMaidFarm.class
            .getDeclaredMethod("pathEndsWithinReach", PathEntity.class, int.class, int.class, int.class, double.class);
        reach.setAccessible(true);
        path.setAccessible(true);
        world.setBlock(44, 80, 40, Blocks.stone);
        for (var task : List.of(new TaskNormalFarm(), new TaskGrass(), new TaskSnow())) {
            var goal = new EntityAIMaidFarm(maid, task);
            double radius = task.getCloseEnoughDist();
            check(radius == 1.0, "upstream base center reach");
            for (double dx : new double[] { 0.999, 1, 1.001, 2.5 }) {
                maid.setPosition(43.5 + dx, 79.5, 40.5);
                check((boolean) reach.invoke(goal, 43, 80, 40, radius * radius) == (dx <= radius), "horizontal reach");
            }
            maid.setPosition(43.5, 80.5, 40.5);
            check((boolean) reach.invoke(goal, 43, 80, 40, radius * radius), "vertical boundary");
            for (int x : new int[] { 43, 44 }) {
                var partial = new PathEntity(new PathPoint[] { new PathPoint(x, 80, 40) });
                check((boolean) path.invoke(goal, partial, 43, 80, 40, radius * radius) == (x == 43), "partial path");
            }
        }
    }
}
