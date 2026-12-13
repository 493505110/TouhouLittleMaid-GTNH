package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.EntityAITempt;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.potion.Potion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.world.BlockEvent;

import com.github.tartaricacid.touhoulittlemaid.block.BlockJoy;
import com.github.tartaricacid.touhoulittlemaid.block.BlockPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.properties.GomokuPart;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidEdible;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidExtinguish;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHome;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockAction;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidLandNodeEvaluatorProbe;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidPathFindingBFS;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidSwimPathFinder;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackFurnace;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.item.AbstractEntityFromItem;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.PickType;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityThrowPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBed;
import com.github.tartaricacid.touhoulittlemaid.item.ItemPicnicBasket;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.model.DedicatedMaidModelSpawnChecks;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskBoardGames;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;
import com.github.tartaricacid.touhoulittlemaid.task.TaskNormalFarm;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

/** MIT. Current release behavior through native player, command and navigation entry points. */
public final class DedicatedBehaviorChecks {

    private static final int Y = 100;
    private static final Path NO_AI_STATE = Paths.get("dedicated-behavior-no-ai.dat");
    private final List<Entity> fixtures = new ArrayList<>();
    private WorldServer world;
    private EntityPlayerMP player;
    private ItemStack source;
    private boolean cancelPlacement;
    private boolean cancelPowerJoin;
    private boolean cancelVehicleJoin;
    private boolean cancelJoySeatJoin;
    private Entity canceledJoin;
    private final List<EntityExtinguishingAgent> extinguishJoinAttempts = new ArrayList<>();
    private EntityMaid extinguishJoinMaid;
    private ItemStack extinguishJoinOriginal;
    private ItemStack extinguishJoinReplacement;
    private int extinguishJoinHand;
    private boolean extinguishOwnerReachActive;
    private int extinguishOwnerReachChecks;
    private int placeEvents;
    private int nativeUpdates;
    private int sensorTicks;

    public void check(WorldServer world, String phase) throws Exception {
        this.world = world;
        if ("read".equals(phase)) {
            readNoAi();
            return;
        }
        int previousRange = GeneralConfig.maidNonHomeRange;
        long previousTime = world.getWorldTime();
        boolean previousGriefing = world.getGameRules()
            .getGameRuleBooleanValue("mobGriefing");
        try {
            for (int cx = 28; cx <= 42; cx++) for (int cz = 28; cz <= 39; cz++) {
                world.theChunkProviderServer.loadChunk(cx, cz);
            }
            this.player = player(world);
            picnic();
            pathfindability();
            bedDyes();
            noAi();
            homeRanges();
            navigationAndFood();
            landEvaluator();
            joySeatLifecycle();
            joySeatCancelledJoin();
            extinguishMainhandOnly();
            extinguishJoinHandReferences();
            extinguishOwnerReach();
            new DedicatedScarecrowChecks().check(world, this.player);
            upstreamRound7Wiring();
            upstreamRound8Wiring();
            upstreamRound10Wiring();
            vehicleNameTags();
            vehicleTransfer();
            joyPlayerTransfer();
            broomBoardingBounds();
            powerPointClock();
            canceledItemJoins();
            int spawnConsumptionChecks = new DedicatedMaidSpawnConsumptionChecks().check(world, this.player);
            DedicatedCameraCaptureChecks.check(world);
            new DedicatedSpawnEggChecks().check(world);
            int modelSpawnChecks = DedicatedMaidModelSpawnChecks.check(world);
            new DedicatedChairChecks().check(world);
            System.out.println(
                "DEDICATED_CURRENT_BEHAVIORS_WRITE_PASS nativeEntityUpdates=" + this.nativeUpdates
                    + " picnic=true bedDyes=true noAi=true homeRange=true swimRoute=true edibleGoal=true"
                    + " modelSpawnChecks="
                    + modelSpawnChecks
                    + " spawnConsumptionChecks="
                    + spawnConsumptionChecks);
        } finally {
            this.cancelPlacement = false;
            GeneralConfig.maidNonHomeRange = previousRange;
            world.setWorldTime(previousTime);
            world.getGameRules()
                .setOrCreateGameRule("mobGriefing", Boolean.toString(previousGriefing));
            for (Entity fixture : this.fixtures) fixture.setDead();
        }
    }

    @SubscribeEvent
    public void multiPlace(BlockEvent.MultiPlaceEvent event) {
        if (event.player != this.player || event.placedBlock != ModBlocks.PICNIC_MAT) return;
        this.placeEvents++;
        require(
            event.getReplacedBlockSnapshots()
                .size() == 25,
            "all 25 picnic cells participate in Forge rollback");
        require(event.itemInHand == this.source, "Forge exposes the actual source basket");
        if (this.cancelPlacement) event.setCanceled(true);
    }

    @SubscribeEvent
    public void canceledItemJoin(EntityJoinWorldEvent event) {
        if (event.world != this.world) return;
        if (this.cancelJoySeatJoin && event.entity instanceof EntitySit) {
            require(this.canceledJoin == null, "release canceled joy seat attempts exactly one native join");
            this.canceledJoin = event.entity;
            event.setCanceled(true);
            return;
        }
        if (this.cancelPowerJoin && event.entity instanceof EntityThrowPowerPoint
            || this.cancelVehicleJoin && event.entity instanceof AbstractEntityFromItem) {
            require(this.canceledJoin == null, "release canceled item use attempts exactly one native join");
            this.canceledJoin = event.entity;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void extinguishJoinHandMutation(EntityJoinWorldEvent event) {
        if (event.world != this.world || !(event.entity instanceof EntityExtinguishingAgent agent)) return;
        if (this.extinguishOwnerReachActive) {
            this.extinguishJoinAttempts.add(agent);
            event.setCanceled(true);
            return;
        }
        if (this.extinguishJoinMaid == null) return;
        if (this.extinguishJoinAttempts.isEmpty()) {
            require(
                this.extinguishJoinMaid.getItemInHand(this.extinguishJoinHand) == this.extinguishJoinOriginal,
                "first native extinguishing join observes the original hand reference");
            this.extinguishJoinMaid.getMaidInventory()
                .setInventorySlotContents(this.extinguishJoinHand, this.extinguishJoinReplacement);
        }
        this.extinguishJoinAttempts.add(agent);
        event.setCanceled(true);
    }

    private void vehicleTransfer() {
        EntityBroom original = new EntityBroom(this.world);
        EntityBroom target = new EntityBroom(this.world);
        original.setPosition(610, Y, 600);
        target.setPosition(613, Y, 600);
        this.fixtures.add(original);
        this.fixtures.add(target);
        try {
            require(
                this.world.spawnEntityInWorld(original) && this.world.spawnEntityInWorld(target),
                "release transfer brooms join actual world");
            this.player.setSneaking(false);
            this.player.mountEntity(original);
            require(
                this.player.ridingEntity == original && original.riddenByEntity == this.player,
                "release original native riding relationship exists");
            require(this.player.interactWith(target), "release native click accepts empty broom transfer");
            require(
                this.player.ridingEntity == target && target.riddenByEntity == this.player
                    && original.riddenByEntity == null,
                "release native transfer detaches old broom and attaches target");
            System.out.println("DEDICATED_BROOM_TRANSFER_PASS nativePlayer=true oldDetached=true targetMounted=true");
        } finally {
            this.player.mountEntity(null);
            original.setPosition(620, Y + 10, 620);
            target.setPosition(620, Y + 10, 620);
            this.world.removeEntity(original);
            this.world.removeEntity(target);
        }
    }

    private void joyPlayerTransfer() {
        final int z = 580;
        BlockJoy[] blocks = { (BlockJoy) ModBlocks.KEYBOARD, (BlockJoy) ModBlocks.BOOKSHELF,
            (BlockJoy) ModBlocks.COMPUTER };
        EntityPlayerMP visitor = player(this.world);
        for (int index = 0; index < blocks.length; index++) {
            int x = 650 + 4 * index;
            BlockJoy block = blocks[index];
            floor(x - 2, x + 2, z - 2, z + 2);
            require(this.world.setBlock(x, Y, z, block), "release joy transfer places the actual block");
            boolean pathfindable = index < 2;
            require(
                block.getBlocksMovement(this.world, x, Y, z) == pathfindable,
                "joy block pathfindability matches upstream isPathfindable");
            EntityBroom original = new EntityBroom(this.world);
            original.setPosition(x + 0.5D, Y + 1, z + 1.5D);
            this.fixtures.add(original);
            EntitySit target = null;
            try {
                require(this.world.spawnEntityInWorld(original), "release original joy-transfer broom joins world");
                visitor.inventory.setInventorySlotContents(0, null);
                visitor.setSneaking(false);
                visitor.setPosition(original.posX, original.posY, original.posZ);
                visitor.mountEntity(original);
                require(
                    visitor.ridingEntity == original && original.riddenByEntity == visitor,
                    "release joy transfer starts with reciprocal native riding relationship");
                require(
                    visitor.theItemInWorldManager
                        .activateBlockOrUseItem(visitor, this.world, null, x, Y, z, 1, 0.5F, 1.0F, 0.5F),
                    "release empty-hand native block use accepts joy transfer");
                require(visitor.ridingEntity instanceof EntitySit, "release joy use mounts a production seat");
                target = (EntitySit) visitor.ridingEntity;
                this.fixtures.add(target);
                require(
                    target.riddenByEntity == visitor && original.riddenByEntity == null && !original.isDead,
                    "release joy transfer detaches old broom and mounts the target reciprocally");
                require(
                    this.world.getEntityByID(target.getEntityId()) == target && block.joyType()
                        .equals(target.getJoyType()),
                    "release target seat is indexed and has the actual block joy type");
                require(
                    this.world.getTileEntity(x, Y, z) instanceof TileEntityJoy
                        && ((TileEntityJoy) this.world.getTileEntity(x, Y, z)).getSitEntityId() == target.getEntityId(),
                    "release joy tile records the actual joined seat");
            } finally {
                visitor.mountEntity(null);
                if (target != null) {
                    target.setPosition(620, Y + 10, 620);
                    this.world.removeEntity(target);
                }
                original.setPosition(620, Y + 10, 620);
                this.world.removeEntity(original);
                this.world.setBlockToAir(x, Y, z);
            }
        }
        System.out.println(
            "DEDICATED_JOY_PLAYER_TRANSFER_PASS cases=3 nativeBlockUse=true oldDetached=true"
                + " targetMounted=true actualSocket=false pathfindable=true computerBlocked=true");
    }

    private void pathfindability() {
        final int x = 672, z = 576;
        int altarZ = z;
        int bedFootZ = z + 2;
        int bedHeadZ = z + 3;
        int statueZ = z + 5;
        try {
            require(
                this.world.setBlock(x, Y, altarZ, ModBlocks.ALTAR, 0, 3),
                "release altar pathfindability fixture is placed");
            require(
                this.world.getBlock(x, Y, altarZ) == ModBlocks.ALTAR
                    && !ModBlocks.ALTAR.getBlocksMovement(this.world, x, Y, altarZ),
                "altar remains non-pathfindable like upstream isPathfindable");

            require(
                this.world.setBlock(x, Y, bedFootZ, ModBlocks.MAID_BED, 0, 3),
                "release maid bed foot pathfindability fixture is placed");
            require(
                this.world.getBlock(x, Y, bedFootZ) == ModBlocks.MAID_BED
                    && this.world.getBlockMetadata(x, Y, bedFootZ) == 0
                    && !ModBlocks.MAID_BED.getBlocksMovement(this.world, x, Y, bedFootZ),
                "maid bed foot metadata remains non-pathfindable");

            require(
                this.world.setBlock(x, Y, bedHeadZ, ModBlocks.MAID_BED, 8, 3),
                "release maid bed head pathfindability fixture is placed");
            require(
                this.world.getBlock(x, Y, bedHeadZ) == ModBlocks.MAID_BED
                    && this.world.getBlockMetadata(x, Y, bedHeadZ) == 8
                    && !ModBlocks.MAID_BED.getBlocksMovement(this.world, x, Y, bedHeadZ),
                "maid bed head metadata remains non-pathfindable");

            require(
                this.world.setBlock(x, Y, statueZ, ModBlocks.STATUE, 0, 3),
                "release statue pathfindability fixture is placed");
            require(
                this.world.getBlock(x, Y, statueZ) == ModBlocks.STATUE
                    && !ModBlocks.STATUE.getBlocksMovement(this.world, x, Y, statueZ),
                "statue remains non-pathfindable like upstream isPathfindable");
            System.out.println("DEDICATED_PATHFINDABILITY_PASS altar=false maidBedMetadata=0/8:false statue=false");
        } finally {
            this.world.setBlockToAir(x, Y, altarZ);
            this.world.setBlockToAir(x, Y, bedFootZ);
            this.world.setBlockToAir(x, Y, bedHeadZ);
            this.world.setBlockToAir(x, Y, statueZ);
        }
    }

    private void broomBoardingBounds() {
        final int x = 624, z = 608;
        // Native World updates require every chunk within 32 blocks, including
        // z=40 here; the shared fixture preload ends at z=39.
        for (int cx = (x - 32) >> 4; cx <= (x + 32) >> 4; cx++)
            for (int cz = (z - 32) >> 4; cz <= (z + 32) >> 4; cz++) {
                this.world.theChunkProviderServer.loadChunk(cx, cz);
            }
        require(
            this.world.checkChunksExist(x - 32, 0, z - 32, x + 32, 0, z + 32),
            "release boarding fixture satisfies the native 32-block update gate");
        floor(x - 3, x + 3, z - 3, z + 3);
        for (int[] direction : new int[][] { { 0, 0 }, { 1, 0 }, { 0, 1 }, { -1, 0 }, { 0, -1 } }) {
            EntityBroom broom = new EntityBroom(this.world);
            broom.setPosition(x + 0.5D, Y, z + 0.5D);
            broom.onGround = true;
            broom.setOwner(
                this.player.getUniqueID()
                    .toString());
            this.fixtures.add(broom);
            require(this.world.spawnEntityInWorld(broom), "release boarding broom joins native world");
            EntityMaid candidate = maid(x + 0.5D, z + 0.5D);
            candidate.func_152115_b(
                this.player.getUniqueID()
                    .toString());
            double separation = (broom.width + candidate.width) * 0.5D + 0.2D;
            candidate.setPosition(x + 0.5D + direction[0] * separation, Y, z + 0.5D + direction[1] * separation);
            boolean allowed = direction[0] >= 0 && direction[1] >= 0;
            try {
                require(
                    broom.boundingBox.addCoord(0.5D, 0.1D, 0.5D)
                        .intersectsWith(candidate.boundingBox) == allowed,
                    "release native directional query excludes only the negative outside candidates");
                int before = broom.ticksExisted;
                this.world.updateEntityWithOptionalForce(broom, true);
                require(broom.ticksExisted > before, "release native world update actually ticks the broom");
                require(
                    (broom.getMaidPassenger() == candidate) == allowed,
                    "release broom boarding follows upstream positive-axis query bounds");
                require(
                    allowed ? candidate.ridingEntity != null : candidate.ridingEntity == null,
                    "release boarding result is backed by the native passenger relationship");
            } finally {
                broom.setDead();
                candidate.setDead();
                this.world.removeEntity(broom);
                this.world.removeEntity(candidate);
            }
        }
        System.out.println(
            "DEDICATED_BROOM_BOARDING_BOUNDS_PASS cases=5 nativeWorld=true centre=true positiveXZ=true negativeXZ=false");
    }

    private void canceledItemJoins() {
        StatBase stat = StatList.func_151177_a("stat.touhou_little_maid.usePowerPoint");
        require(stat != null, "release P point use statistic is registered");
        try {
            for (boolean creative : new boolean[] { false, true }) {
                this.player.theItemInWorldManager
                    .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
                this.player.setSneaking(false);
                this.player.setPosition(610, Y, 600);
                ItemStack power = new ItemStack(ModItems.POWER_POINT);
                power.setStackDisplayName("Release canceled projectile");
                NBTTagCompound original = (NBTTagCompound) power.getTagCompound()
                    .copy();
                this.player.inventory.setInventorySlotContents(0, power);
                int before = this.player.func_147099_x()
                    .writeStat(stat);
                this.canceledJoin = null;
                this.cancelPowerJoin = true;
                this.player.theItemInWorldManager.tryUseItem(this.player, this.world, power);
                this.cancelPowerJoin = false;
                require(
                    power.stackSize == (creative ? 1 : 0),
                    "release canceled projectile still consumes survival item");
                require(
                    this.player.getHeldItem() == (creative ? power : null),
                    "release native right click clears spent final P item");
                require(
                    this.player.func_147099_x()
                        .writeStat(stat) == before + 1,
                    "release canceled projectile still awards one use statistic");
                require(original.equals(power.getTagCompound()), "release canceled projectile preserves source NBT");
                verifyCanceledJoin(EntityThrowPowerPoint.class);
                for (boolean broom : new boolean[] { false, true }) {
                    this.world.setBlock(612, Y - 1, 600, Blocks.stone, 0, 2);
                    this.world.setBlockToAir(612, Y, 600);
                    this.world.setBlockToAir(612, Y + 1, 600);
                    ItemStack vehicle = new ItemStack(broom ? ModItems.BROOM : ModItems.CHAIR);
                    vehicle.setStackDisplayName("Release canceled vehicle");
                    if (!broom) ItemChair
                        .setData(vehicle, new ItemChair.Data("touhou_little_maid:cushion", .375F, false, true));
                    NBTTagCompound source = (NBTTagCompound) vehicle.getTagCompound()
                        .copy();
                    this.player.inventory.setInventorySlotContents(0, vehicle);
                    this.canceledJoin = null;
                    this.cancelVehicleJoin = true;
                    require(
                        this.player.theItemInWorldManager
                            .activateBlockOrUseItem(this.player, this.world, vehicle, 612, Y - 1, 600, 1, .5F, 1, .5F),
                        "release vehicle item use succeeds despite native join cancellation");
                    this.cancelVehicleJoin = false;
                    require(
                        vehicle.stackSize == (creative ? 1 : 0),
                        "release canceled placement spends survival item and preserves creative stock");
                    require(source.equals(vehicle.getTagCompound()), "release canceled placement preserves source NBT");
                    verifyCanceledJoin(broom ? EntityBroom.class : EntityChair.class);
                    require(
                        vehicle.getDisplayName()
                            .equals(((AbstractEntityFromItem) this.canceledJoin).getCustomName()),
                        "release canceled candidate retains supplied name");
                }
            }
            System.out.println(
                "DEDICATED_CANCELED_ITEM_JOIN_PASS cases=6 nativeItemUse=true worldRejected=true survival=true creative=true powerStat=true nbt=true");
        } finally {
            this.cancelPowerJoin = this.cancelVehicleJoin = false;
            this.canceledJoin = null;
            this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
            this.player.inventory.setInventorySlotContents(0, null);
        }
    }

    private void verifyCanceledJoin(Class<? extends Entity> type) {
        require(
            this.canceledJoin != null && this.canceledJoin.getClass() == type,
            "release item reaches actual registered entity join");
        require(
            !this.world.loadedEntityList.contains(this.canceledJoin)
                && this.world.getEntityByID(this.canceledJoin.getEntityId()) != this.canceledJoin,
            "release Forge cancellation excludes candidate from actual world indexes");
    }

    private void powerPointClock() {
        // Keep the native World update's 32-block chunk guard inside the loaded fixture area.
        final int x = 610, z = 600;
        floor(x - 2, x + 6, z - 2, z + 2);
        EntityPlayerMP follower = player(this.world);
        new EmbeddedChannel(follower.playerNetServerHandler.netManager);
        follower.setPosition(x + 4, Y, z);
        require(this.world.spawnEntityInWorld(follower), "release P point seeker joins native player lookup");
        this.fixtures.add(follower);
        follower.setPosition(x + 4, Y, z);
        EntityPowerPoint point = new EntityPowerPoint(this.world, x, Y, z, 17);
        point.setEntityId(1000000);
        require(this.world.spawnEntityInWorld(point), "release P point joins a loaded native chunk");
        this.fixtures.add(point);
        try {
            for (int frame = 1; frame <= 22; frame++) {
                point.setPosition(x, Y, z);
                point.motionX = point.motionY = point.motionZ = 0;
                this.world.updateEntity(point);
                require(point.ticksExisted == frame, "release native World advances P point counter once");
                require(
                    frame < 22 ? point.motionX == 0 : point.motionX > 0,
                    "release P point follows the upstream independent query phase");
            }
            NBTTagCompound saved = new NBTTagCompound();
            point.writeToNBT(saved);
            require(saved.getShort("Age") == 22 && saved.getShort("Value") == 17, "release P point NBT age and value");
            System.out.println("DEDICATED_POWER_POINT_CLOCK_PASS frames=22 nativeWorld=true phase=true nbt=true");
        } finally {
            this.world.removeEntity(point);
            this.world.removeEntity(follower);
        }
    }

    private void vehicleNameTags() {
        try {
            for (boolean broom : new boolean[] { false, true }) {
                for (int mode = 0; mode < 3; mode++) {
                    boolean creative = mode == 1;
                    int count = mode == 2 ? 1 : 2;
                    this.player.theItemInWorldManager
                        .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
                    this.player.setSneaking(true);
                    AbstractEntityFromItem vehicle = broom ? new EntityBroom(this.world) : new EntityChair(this.world);
                    vehicle.setPosition(612, Y, 600);
                    require(this.world.spawnEntityInWorld(vehicle), "release naming target joins registered world");
                    this.fixtures.add(vehicle);
                    ItemStack tag = new ItemStack(Items.name_tag, count);
                    tag.setStackDisplayName("Release vehicle name");
                    tag.getTagCompound()
                        .setString("Unrelated", "release-kept");
                    NBTTagCompound original = (NBTTagCompound) tag.getTagCompound()
                        .copy();
                    this.player.inventory.setInventorySlotContents(0, tag);
                    require(this.player.interactWith(vehicle), "release native player applies named tag");
                    require(
                        tag.getDisplayName()
                            .equals(vehicle.getCustomName()),
                        "release actual vehicle renamed");
                    require(
                        tag.stackSize == (creative ? count : count - 1),
                        "release native creative quantity restoration");
                    require(original.equals(tag.getTagCompound()), "release name tag NBT remains intact");
                    require(
                        this.player.getHeldItem() == (mode == 2 ? null : tag),
                        "release last tag clears native slot");
                    require(this.player.ridingEntity == null, "release naming precedes mount");
                    NBTTagCompound saved = new NBTTagCompound();
                    vehicle.writeToNBT(saved);
                    AbstractEntityFromItem loaded = broom ? new EntityBroom(this.world) : new EntityChair(this.world);
                    loaded.readFromNBT(saved);
                    require(
                        tag.getDisplayName()
                            .equals(loaded.getCustomName()),
                        "release vehicle name survives NBT");
                    for (int slot = 0; slot < 9; slot++) this.player.inventory.setInventorySlotContents(slot, null);
                    this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.CREATIVE);
                    require(
                        ForgeHooks.onPickBlock(new MovingObjectPosition(vehicle), this.player, this.world),
                        "release actual Forge pick-block entry copies the named vehicle");
                    ItemStack picked = this.player.getHeldItem();
                    require(
                        picked != null && picked.getItem() == (broom ? ModItems.BROOM : ModItems.CHAIR)
                            && !picked.hasDisplayName()
                            && ItemStack.areItemStackTagsEqual(picked, loaded.getPickedResult(null)),
                        "release native pick preserves vehicle settings without copying its entity name");
                    this.player.theItemInWorldManager
                        .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
                    require(
                        vehicle.attackEntityFrom(DamageSource.causePlayerDamage(this.player), 1.0F) && vehicle.isDead,
                        "release native sneak attack recovers the named vehicle");
                    List<EntityItem> recovered = drops(612, 600, broom ? ModItems.BROOM : ModItems.CHAIR);
                    require(
                        recovered.size() == 1 && recovered.get(0)
                            .getEntityItem()
                            .hasDisplayName()
                            && tag.getDisplayName()
                                .equals(
                                    recovered.get(0)
                                        .getEntityItem()
                                        .getDisplayName()),
                        "release actual recovery emits one vehicle item with the entity name");
                    // Chunk queries still include dead items until the next world tick.
                    // Move the verified recovery out of the following placement fixture first.
                    recovered.get(0)
                        .setPosition(620, Y + 10, 620);
                    this.world.removeEntity(recovered.get(0));
                    this.fixtures.addAll(recovered);
                    // World removes dead chunk entries on its next tick, after these synchronous checks.
                    vehicle.setPosition(620, Y + 10, 620);
                    this.world.removeEntity(vehicle);
                }
            }
            System.out.println(
                "DEDICATED_VEHICLE_NAME_TAG_PASS cases=6 nativePlayer=true survival=true creative=true last=true nbt=true");
            System.out.println(
                "DEDICATED_VEHICLE_PICK_RECOVERY_PASS cases=6 nativePick=true unnamedPick=true namedRecovery=true");
        } finally {
            this.player.setSneaking(false);
            this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
            this.player.inventory.setInventorySlotContents(0, null);
        }
    }

    private void picnic() {
        final int x = 520, z = 520;
        floor(x - 3, x + 3, z - 3, z + 3);
        this.player.setPosition(x + 0.5D, Y, z - 4.0D);
        this.source = basket();
        ItemStack original = this.source.copy();
        this.player.inventory.setInventorySlotContents(0, this.source);
        this.placeEvents = 0;
        require(place(x, z), "native survival basket placement");
        require(
            this.source.stackSize == 0 && this.placeEvents == 1,
            "survival charges one basket through real Forge event");
        TileEntityPicnicMat mat = (TileEntityPicnicMat) this.world.getTileEntity(x, Y, z);
        require(mat != null && mat.isCenter(), "native picnic center exists");
        for (int dx = -BlockPicnicMat.RADIUS; dx <= BlockPicnicMat.RADIUS; dx++) {
            for (int dz = -BlockPicnicMat.RADIUS; dz <= BlockPicnicMat.RADIUS; dz++) {
                require(
                    ModBlocks.PICNIC_MAT.getBlocksMovement(this.world, x + dx, Y, z + dz),
                    "picnic mat cells remain pathfindable like upstream isPathfindable");
            }
        }
        ItemStack[] expected = ItemPicnicBasket.readContainer(original);
        for (int slot = 0; slot < expected.length; slot++) {
            require(
                ItemStack.areItemStacksEqual(expected[slot], mat.getStackInSlot(slot)),
                "picnic center food slot " + slot);
        }
        this.player.inventory.setInventorySlotContents(0, null);
        require(this.player.theItemInWorldManager.tryHarvestBlock(x + 2, Y, z), "native side mat harvest");
        List<EntityItem> drops = drops(x, z, ModItems.PICNIC_BASKET);
        require(
            drops.size() == 1 && drops.get(0)
                .getEntityItem().stackSize == 1,
            "harvest returns exactly one basket");
        ItemStack[] returned = ItemPicnicBasket.readContainer(
            drops.get(0)
                .getEntityItem());
        for (int slot = 0; slot < expected.length; slot++) {
            require(
                ItemStack.areItemStacksEqual(expected[slot], returned[slot]),
                "harvest preserves food slot " + slot);
        }
        drops.get(0)
            .setDead();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            require(this.world.isAirBlock(x + dx, Y, z + dz), "side harvest removes the complete mat");
        }
        this.source = basket();
        original = this.source.copy();
        this.player.inventory.setInventorySlotContents(0, this.source);
        this.placeEvents = 0;
        this.cancelPlacement = true;
        try {
            require(!place(x, z), "native basket placement is canceled by Forge");
        } finally {
            this.cancelPlacement = false;
        }
        require(
            this.placeEvents == 1 && ItemStack.areItemStacksEqual(original, this.source),
            "cancel preserves exact basket and NBT");
        require(drops(x, z, ModItems.PICNIC_BASKET).isEmpty(), "rollback creates no duplicate basket drop");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            require(
                this.world.isAirBlock(x + dx, Y, z + dz) && this.world.getTileEntity(x + dx, Y, z + dz) == null,
                "rollback removes mat and tile");
        }
        System.out.println(
            "DEDICATED_PICNIC_NATIVE_PASS survival=true sideHarvest=true foodSlots=9 cancelConservation=true"
                + " pathfindable=true");
    }

    private static ItemStack basket() {
        ItemStack basket = new ItemStack(ModItems.PICNIC_BASKET);
        ItemStack[] contents = new ItemStack[ItemPicnicBasket.SLOT_COUNT];
        for (int slot = 0; slot < contents.length; slot++) {
            contents[slot] = new ItemStack(Items.bread, slot + 1);
            contents[slot].stackTagCompound = new NBTTagCompound();
            contents[slot].stackTagCompound.setInteger("DedicatedFoodSlot", slot);
        }
        ItemPicnicBasket.writeContainer(basket, contents);
        return basket;
    }

    private void bedDyes() {
        final int x = 536, z = 520;
        int[] metadata = { 15, 0, 11, 4, 2, 5, 9 };
        int[] colors = { 0, 15, 4, 11, 13, 10, 6 };
        for (int index = 0; index < metadata.length; index++) {
            floor(x - 2, x + 2, z - 2, z + 3);
            for (EntityItem drop : drops(x, z, Item.getItemFromBlock(ModBlocks.MAID_BED))) drop.setDead();
            ItemStack bed = new ItemStack(Item.getItemFromBlock(ModBlocks.MAID_BED));
            ItemMaidBed.setColor(bed, colors[index] == 6 ? 0 : 6);
            this.player.rotationYaw = 0.0F;
            this.player.setPosition(x + 0.5D, Y, z - 3.0D);
            this.player.inventory.setInventorySlotContents(0, bed);
            require(place(x, z), "native colored bed placement");
            require(
                this.world.getBlock(x, Y, z) == ModBlocks.MAID_BED
                    && this.world.getBlock(x, Y, z + 1) == ModBlocks.MAID_BED,
                "native two-part bed");
            ItemStack dye = new ItemStack(Items.dye, 3, metadata[index]);
            this.player.inventory.setInventorySlotContents(0, dye);
            require(
                this.player.theItemInWorldManager.activateBlockOrUseItem(
                    this.player,
                    this.world,
                    dye,
                    x,
                    Y,
                    (index & 1) == 0 ? z : z + 1,
                    1,
                    0.5F,
                    0.5F,
                    0.5F),
                "native dye activation");
            TileEntityMaidBed head = (TileEntityMaidBed) this.world.getTileEntity(x, Y, z + 1);
            require(
                head != null && head.getColor() == colors[index] && dye.stackSize == 2,
                "semantic color and survival dye cost metadata=" + metadata[index]);
        }
        System.out.println("DEDICATED_BED_DYE_NATIVE_PASS semanticColors=7 survivalCost=true bothEntryParts=true");
    }

    private void noAi() throws Exception {
        final int x = 520, z = 548;
        this.world.setWorldTime(1000L);
        floor(x - 4, x + 14, z - 4, z + 4);
        EntityMaid maid = maid(x + 0.5D, z + 0.5D);
        maid.setHomeMode(true);
        require(maid.setTask(TaskNormalFarm.ID), "NoAI fixture uses actual farming task");
        this.world.setBlock(x + 6, Y - 1, z, Blocks.farmland, 7, 3);
        this.world.setBlock(x + 6, Y, z, Blocks.wheat, 7, 3);
        CountingGoal goal = new CountingGoal();
        maid.tasks.addTask(0, goal);
        maid.getBrain()
            .addSensor(1, entity -> this.sensorTicks++);
        advance(maid, 3);
        require(goal.updates > 0 && this.sensorTicks > 0, "native scheduler and Brain sensor initially run");
        require(this.world.getBlockMetadata(x + 6, Y, z) == 7, "ripe target is not already harvested");
        Sender sender = new Sender(this.world, true);
        require(
            execute(new Sender(this.world, false), maid, "no_ai true") == 0 && !maid.isNoAi(),
            "registered command permission gate");
        require(execute(sender, maid, "no_ai true") == 1 && maid.isNoAi(), "registered no_ai true command");
        require(
            goal.resets == 1 && maid.getNavigator()
                .noPath(),
            "disable resets running goal and navigation");
        int frozenGoal = goal.updates, frozenSensor = this.sensorTicks;
        for (int i = 0; i < 40; i++) {
            maid.getNavigator()
                .tryMoveToXYZ(x + 6.5D, Y, z + 0.5D, EntityMaid.TASK_SPEED);
            maid.getJumpHelper()
                .setJumping();
            advance(maid, 1);
            require(
                maid.getNavigator()
                    .noPath() && !maid.isJumping,
                "NoAI continuously clears new movement requests");
        }
        require(goal.updates == frozenGoal && this.sensorTicks == frozenSensor, "native goals and Brain stay paused");
        require(this.world.getBlockMetadata(x + 6, Y, z) == 7, "disabled maid does not harvest");
        require(execute(sender, maid, "xp 73") == 1 && maid.getExperience() == 73, "existing XP command still works");
        require(!Files.exists(NO_AI_STATE), "fresh behavior write NBT path");
        NBTTagCompound saved = new NBTTagCompound();
        maid.writeEntityToNBT(saved);
        require(saved.getBoolean("NoAI"), "disabled state saved in explicit NoAI tag");
        try (OutputStream output = Files.newOutputStream(NO_AI_STATE)) {
            CompressedStreamTools.writeCompressed(saved, output);
        }
        require(execute(sender, maid, "no_ai false") == 1 && !maid.isNoAi(), "registered command restores AI");
        advance(maid, 260);
        require(goal.updates > frozenGoal && this.sensorTicks > frozenSensor, "native goals and Brain resume");
        require(
            this.world.getBlock(x + 6, Y, z) == Blocks.wheat && this.world.getBlockMetadata(x + 6, Y, z) < 7
                && count(maid, Items.wheat) > 0,
            "re-enabled production farm reaches and harvests actual wheat");
        require(maid.getExperience() == 73, "XP remains stable through re-enable and work");
        System.out.println("DEDICATED_NO_AI_COMMAND_PASS nativePauseUpdates=40 resumedFarm=true diskNBTWritten=true");
    }

    private void readNoAi() throws Exception {
        NBTTagCompound saved;
        try (InputStream input = Files.newInputStream(NO_AI_STATE)) {
            saved = CompressedStreamTools.readCompressed(input);
        }
        EntityMaid restored = new EntityMaid(this.world);
        restored.readEntityFromNBT(saved);
        require(restored.isNoAi() && restored.getExperience() == 73, "NoAI and XP survive separate dedicated JVM");
        restored.setNoAi(false);
        require(!restored.isNoAi(), "restored disabled maid can be re-enabled");
        saved.removeTag("NoAI");
        EntityMaid legacy = new EntityMaid(this.world);
        legacy.readEntityFromNBT(saved);
        require(!legacy.isNoAi(), "legacy missing NoAI tag defaults to enabled");
        restored.setDead();
        legacy.setDead();
        System.out.println("DEDICATED_NO_AI_CROSS_JVM_NBT_PASS disabled=true xp=73 legacyDefault=true");
    }

    private void homeRanges() {
        this.world.setWorldTime(13000L);
        final int x = 552, z = 548;
        floor(x - 2, x + 20, z - 3, z + 3);
        homeRange(x, z, 8, 10, false);
        homeRange(x, z, 20, 16, true);
        System.out.println(
            "DEDICATED_NON_HOME_RANGE_PASS default8Rejects10=true configured20Accepts16=true nativeRoute=true");
    }

    private void homeRange(int x, int z, int radius, int distance, boolean expected) {
        GeneralConfig.maidNonHomeRange = radius;
        EntityMaid maid = maid(x + 0.5D, z + 0.5D);
        require(!maid.isHomeMode() && !maid.hasHome(), "actual non-home activity search");
        maid.getBrain()
            .tick();
        this.world.setBlock(x + distance, Y, z, ModBlocks.KEYBOARD);
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute() == expected, "non-home candidate radius=" + radius);
        if (expected) {
            goal.startExecuting();
            PathEntity route = maid.getNavigator()
                .getPath();
            PathPoint end = route == null ? null : route.getFinalPathPoint();
            require(
                end != null && Math.abs(end.xCoord - x - distance) <= 1,
                "native route approaches selected keyboard");
            goal.resetTask();
        }
        this.world.setBlockToAir(x + distance, Y, z);
        maid.setDead();
    }

    private void navigationAndFood() {
        this.world.setWorldTime(1000L);
        this.world.getGameRules()
            .setOrCreateGameRule("mobGriefing", "true");
        GeneralConfig.maidNonHomeRange = 8;
        final int x = 552, z = 520;
        floor(x - 3, x + 5, z - 3, z + 3);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            for (int y = Y; y <= Y + 2; y++) {
                if (dx != 0 || dz != 0 || y == Y + 2) this.world.setBlock(x + dx, y, z + dz, Blocks.stone);
            }
        }
        EntityMaid eater = maid(x + 0.65D, z + 0.5D);
        eater.setHomeMode(true);
        eater.getBrain()
            .tick();
        this.world.setBlock(x + 2, Y - 1, z, ModBlocks.SNACK_CABINET);
        this.world.setBlock(x + 2, Y, z, Blocks.cake, 0, 3);
        eater.getBrain()
            .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
        EntityAIMaidEdible goal = new EntityAIMaidEdible(eater);
        require(!goal.shouldExecute(), "production edible search rejects nearby cake behind sealed wall");
        require(this.world.getBlockMetadata(x + 2, Y, z) == 0, "blocked cake is not consumed");
        this.world.setBlockToAir(x + 1, Y, z);
        this.world.setBlockToAir(x + 1, Y + 1, z);
        goal = new EntityAIMaidEdible(eater);
        require(goal.shouldExecute(), "opening the same wall makes default cake selectable");
        goal.startExecuting();
        goal.updateTask();
        require(
            this.world.getBlockMetadata(x + 2, Y, z) == 1 && !goal.continueExecuting(),
            "actual default cake callback consumes one bite and clears goal");
        eater.setDead();
        final int waterX = 520, waterZ = 536;
        floor(waterX, waterX + 10, waterZ, waterZ + 4);
        for (int px = waterX; px <= waterX + 10; px++) for (int pz = waterZ; pz <= waterZ + 4; pz++) {
            for (int y = Y; y <= Y + 3; y++) this.world.setBlock(px, y, pz, Blocks.water, 0, 2);
            this.world.setBlock(px, Y + 4, pz, Blocks.stone);
        }
        EntityMaid swimmer = maid(waterX + 1.5D, waterZ + 2.5D);
        swimmer.setPosition(waterX + 1.5D, Y + 1.0D, waterZ + 2.5D);
        require(swimmer.handleWaterMovement() && swimmer.isInWater(), "real submerged maid activates water navigation");
        PathEntity route = swimmer.getNavigator()
            .getPathToXYZ(waterX + 7.5D, Y + 1, waterZ + 2.5D);
        require(
            route instanceof MaidSwimPathFinder.SwimPath && ((MaidSwimPathFinder.SwimPath) route).canReach(),
            "production navigator finds complete underwater target route");
        PathPoint end = route.getFinalPathPoint();
        require(
            end != null && end.xCoord == waterX + 7 && end.yCoord == Y + 1 && end.zCoord == waterZ + 2,
            "underwater route reaches the requested cell");
        require(
            swimmer.getNavigator()
                .setPath(route, EntityMaid.TASK_SPEED),
            "production navigator accepts underwater route");
        System.out.println("DEDICATED_NAVIGATION_FOOD_PASS sealedRejected=true defaultCakeBites=1 swimRouteOnly=true");
    }

    private void floor(int minX, int maxX, int minZ, int maxZ) {
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            this.world.setBlock(x, Y - 1, z, Blocks.stone, 0, 2);
            for (int y = Y; y <= Y + 4; y++) this.world.setBlock(x, y, z, Blocks.air, 0, 2);
        }
    }

    private void landEvaluator() {
        final int x = 592, z = 560;
        floor(x - 2, x + 4, z - 2, z + 2);
        EntityMaid walker = maid(x + 0.5D, z + 0.5D);
        PathPoint from = new PathPoint(x, Y, z);
        PathPoint adjacent = new PathPoint(x + 1, Y, z);
        this.world.setBlock(x + 1, Y, z, Blocks.trapdoor, 0, 2);
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(walker, from, adjacent),
            "modern TRAPDOOR node is accepted through release evaluator");
        require(
            new MaidPathFindingBFS(walker).canPathReach(x + 1, Y, z),
            "food BFS uses the same accepted trapdoor graph");
        PathEntity route = walker.getNavigator()
            .getPathToXYZ(x + 1.5D, Y, z + 0.5D);
        require(
            route != null && route.getFinalPathPoint()
                .equals(adjacent),
            "ordinary release navigation reaches the same trapdoor node");

        this.world.setBlockToAir(x + 1, Y, z);
        this.world.setBlockToAir(x, Y - 1, z);
        this.world.setBlockToAir(x, Y - 2, z);
        walker.setPosition(x + 0.1D, Y, z + 0.1D);
        walker.onGround = true;
        require(
            MaidLandNodeEvaluatorProbe.start(walker)
                .equals(new PathPoint(x - 1, Y, z - 1)),
            "OPEN center falls back to the first supported bounding-box corner");

        this.world.setBlock(x, Y - 1, z, Blocks.stone, 0, 2);
        walker.setPosition(x + 0.5D, Y, z + 0.5D);
        walker.onGround = true;
        for (int y = Y - 1; y >= Y - 3; y--) this.world.setBlockToAir(x + 1, y, z);
        this.world.setBlock(x + 1, Y - 4, z, Blocks.stone, 0, 2);
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(walker, from, new PathPoint(x + 1, Y - 3, z)),
            "typed falling accepts default three-block safe drop");
        this.world.setBlockToAir(x + 1, Y - 4, z);
        this.world.setBlock(x + 1, Y - 5, z, Blocks.stone, 0, 2);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(walker, from, new PathPoint(x + 1, Y - 4, z)),
            "typed falling rejects a four-block drop");
        this.world.setBlockToAir(x + 2, Y - 1, z);
        this.world.setBlock(x + 2, Y - 2, z, Blocks.stone, 0, 2);
        require(
            MaidLandNodeEvaluatorProbe
                .recoversAfterDeepFall(walker, from, new PathPoint(x + 2, Y - 1, z), new PathPoint(x + 1, Y - 4, z)),
            "one search recovers a landing rejected earlier from a greater height");
        walker.setDead();
        System.out.println(
            "DEDICATED_LAND_EVALUATOR_PASS trapdoor=true sharedFoodGraph=true cornerStart=true safeFall=true"
                + " fallReapproach=true");
    }

    private void joySeatLifecycle() {
        final int x = 638, z = 600;
        floor(x - 3, x + 4, z - 3, z + 3);
        long previousTime = this.world.getWorldTime();
        this.world.setBlock(x, Y, z, ModBlocks.GOMOKU, GomokuPart.CENTER.ordinal(), 2);
        require(
            this.world
                .getTileEntity(x, Y, z) instanceof com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard,
            "Gomoku center exposes its real board tile entity");
        try {
            this.world.setWorldTime(13000L);
            EntityMaid idleMaid = maid(x + 2.5D, z + 0.5D);
            EntitySit idleSeat = new EntitySit(
                this.world,
                x + 2.5D,
                Y + 0.25D,
                z + 0.5D,
                EntitySit.BOARD_GAME,
                x,
                Y,
                z);
            require(this.world.spawnEntityInWorld(idleSeat), "spawn IDLE Gomoku seat");
            this.fixtures.add(idleSeat);
            idleMaid.mountEntity(idleSeat);
            advance(idleMaid, 1);
            require(
                idleMaid.getBrain()
                    .getBaseActivity() == MaidActivity.IDLE,
                "native maid update resolves the current IDLE schedule before seat eligibility");
            advanceSeat(idleSeat, 20);
            require(idleMaid.ridingEntity == idleSeat, "IDLE schedule keeps a maid on any joy seat");

            this.world.setWorldTime(0L);
            EntityMaid gameMaid = maid(x + 2.5D, z + 1.5D);
            gameMaid.setSchedule(MaidSchedule.ALL);
            require(gameMaid.getSchedule() == MaidSchedule.ALL, "work seat uses an all-work schedule");
            require(gameMaid.setTask(TaskBoardGames.ID), "work seat uses the registered board-game task");
            EntitySit gameSeat = new EntitySit(
                this.world,
                x + 2.5D,
                Y + 0.25D,
                z + 1.5D,
                EntitySit.BOARD_GAME,
                x,
                Y,
                z);
            require(this.world.spawnEntityInWorld(gameSeat), "spawn WORK Gomoku seat");
            this.fixtures.add(gameSeat);
            gameMaid.mountEntity(gameSeat);
            advance(gameMaid, 1);
            require(
                gameMaid.getBrain()
                    .getBaseActivity() == MaidActivity.WORK,
                "native maid update resolves the current WORK schedule before seat eligibility");
            advanceSeat(gameSeat, 20);
            require(gameMaid.ridingEntity == gameSeat, "board-game work task opts into its Gomoku seat");

            EntityMaid otherWork = maid(x + 2.5D, z - 1.5D);
            otherWork.setSchedule(MaidSchedule.ALL);
            require(otherWork.getSchedule() == MaidSchedule.ALL, "generic work seat uses an all-work schedule");
            require(otherWork.setTask(TaskIdle.ID), "generic work seat uses the default task");
            int joyX = x + 4;
            this.world.setBlock(joyX, Y, z, ModBlocks.KEYBOARD, 0, 2);
            com.github.tartaricacid.touhoulittlemaid.block.BlockJoy keyboard = (com.github.tartaricacid.touhoulittlemaid.block.BlockJoy) ModBlocks.KEYBOARD;
            require(
                this.world.getTileEntity(
                    joyX,
                    Y,
                    z) instanceof com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy,
                "keyboard exposes its real joy tile entity");
            EntitySit workSeat = new EntitySit(
                this.world,
                joyX + 0.5D,
                Y + 0.25D,
                z + 0.5D,
                keyboard.joyType(),
                joyX,
                Y,
                z);
            require(this.world.spawnEntityInWorld(workSeat), "spawn generic work seat");
            this.fixtures.add(workSeat);
            otherWork.mountEntity(workSeat);
            advance(otherWork, 1);
            require(
                otherWork.getBrain()
                    .getBaseActivity() == MaidActivity.WORK,
                "native maid update resolves generic WORK eligibility");
            advanceSeat(workSeat, 19);
            require(otherWork.ridingEntity == workSeat, "work-seat eligibility is checked on the upstream cadence");
            advanceSeat(workSeat, 1);
            require(otherWork.ridingEntity == null, "work tasks without a joy-seat opt-in dismount after the check");

            this.world.setWorldTime(13000L);
            otherWork.setSchedule(MaidSchedule.DAY);
            EntitySit hurtSeat = mountJoySeat(otherWork, joyX, z, keyboard.joyType());
            hurtAtJoy(otherWork, hurtSeat);
            require(
                otherWork.getBrain()
                    .getBaseActivity() == MaidActivity.PANIC,
                "hurt-only fixture keeps PANIC distinct from its IDLE day schedule");

            advanceSeat(gameSeat, 6002);
            require(
                gameMaid.ridingEntity == gameSeat && gameSeat.riddenByEntity == gameMaid && !gameSeat.isDead,
                "all-work board-game session remains seated beyond the old 6000-update limit");
            hurtAtJoy(gameMaid, gameSeat);

            this.world.setWorldTime(18000L);
            require(
                otherWork.getBrain()
                    .getBaseActivity() == MaidActivity.PANIC,
                "REST boundary fixture still has an independent active panic window");
            advanceSeat(hurtSeat, 20);
            require(otherWork.ridingEntity == null, "REST day schedule ends joy seating even during PANIC");

            this.world.setWorldTime(13000L);
            EntityMaid threatened = maid(joyX + 0.5D, z + 0.5D);
            EntitySit threatenedSeat = mountJoySeat(threatened, joyX, z, keyboard.joyType());
            advance(threatened, 1);
            require(
                threatened.getBrain()
                    .getBaseActivity() == MaidActivity.IDLE,
                "hostile control starts with the native IDLE activity and no damage");
            EntityCreeper hostile = new EntityCreeper(this.world);
            hostile.setPosition(joyX + 0.5D, Y, z + 2.5D);
            this.fixtures.add(hostile);
            require(this.world.spawnEntityInWorld(hostile), "real hostile joins the joy-seat control world");
            try {
                require(threatened.canEntityBeSeen(hostile), "the native sensor can see the real hostile");
                for (int tick = 0; tick < 40 && threatened.ridingEntity == threatenedSeat; tick++) {
                    advance(threatened, 1);
                }
                require(
                    threatened.getBrain()
                        .getNearestHostile() == hostile,
                    "native Brain senses the actual hostile without injected memory");
                require(
                    threatened.ridingEntity == null && threatenedSeat.riddenByEntity == null
                        && threatened.getBrain()
                            .getActivity() == MaidActivity.PANIC,
                    "native danger handling releases the joy seat independently of seat schedule checks");
            } finally {
                hostile.setDead();
                this.world.removeEntity(hostile);
            }
            int reloadBreakX = x + 7;
            this.world.setBlock(reloadBreakX, Y, z, ModBlocks.KEYBOARD, 0, 2);
            EntitySit reloadedSeat = new EntitySit(
                this.world,
                reloadBreakX + 0.5D,
                Y + 0.25D,
                z + 0.5D,
                keyboard.joyType(),
                reloadBreakX,
                Y,
                z);
            require(this.world.spawnEntityInWorld(reloadedSeat), "spawn joy seat before tile reload");
            this.fixtures.add(reloadedSeat);
            EntityMaid reloadPassenger = maid(reloadBreakX + 0.5D, z + 0.5D);
            reloadPassenger.mountEntity(reloadedSeat);
            require(
                reloadPassenger.ridingEntity == reloadedSeat && reloadedSeat.riddenByEntity == reloadPassenger,
                "joy seat has its real maid passenger before tile reload");
            com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy reloadedTile = (com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy) this.world
                .getTileEntity(reloadBreakX, Y, z);
            reloadedTile.setSitEntityId(reloadedSeat.getEntityId());
            net.minecraft.nbt.NBTTagCompound savedTile = new net.minecraft.nbt.NBTTagCompound();
            reloadedTile.writeToNBT(savedTile);
            reloadedTile.readFromNBT(savedTile);
            require(reloadedTile.getSitEntityId() == -1, "joy tile reload clears its nonpersistent runtime entity id");
            keyboard.breakBlock(this.world, reloadBreakX, Y, z, ModBlocks.KEYBOARD, 0);
            require(reloadedSeat.isDead, "joy block removal finds and kills its seat by associated coordinates");
            require(
                reloadPassenger.ridingEntity == null && reloadedSeat.riddenByEntity == null,
                "removing the reloaded joy seat releases its passenger immediately");
            System.out.println(
                "DEDICATED_JOY_SEAT_LIFECYCLE_PASS cases=8 idleAnyJoy=true workOptIn=true cadence=20"
                    + " hurtNoHostile=true longBoardUpdates=6002 pureSchedule=true actualHostile=true rest=true");
        } finally {
            this.world.setWorldTime(previousTime);
            this.world.setBlockToAir(x, Y, z);
            this.world.setBlockToAir(x + 4, Y, z);
        }
    }

    private void joySeatCancelledJoin() {
        final int x = 646, z = 606;
        BlockJoy keyboard = (BlockJoy) ModBlocks.KEYBOARD;
        EntityPlayerMP player = this.player;
        int selectedSlot = player.inventory.currentItem;
        ItemStack previousHand = player.getHeldItem();
        Entity previousVehicle = player.ridingEntity;
        double previousX = player.posX, previousY = player.posY, previousZ = player.posZ;
        float previousYaw = player.rotationYaw, previousPitch = player.rotationPitch;
        boolean previousSneaking = player.isSneaking();
        EntityMaid maid = null;
        EntitySit playerSeat = null, maidSeat = null;
        floor(x - 2, x + 2, z - 2, z + 2);
        try {
            player.mountEntity(null);
            player.inventory.setInventorySlotContents(selectedSlot, null);
            player.setPosition(x + 0.5D, Y, z + 2.5D);
            player.setSneaking(false);
            this.world.setBlock(x, Y, z, ModBlocks.KEYBOARD, 0, 2);
            TileEntityJoy playerTile = (TileEntityJoy) this.world.getTileEntity(x, Y, z);
            require(playerTile != null, "player join-cancel joy fixture exposes its tile");
            this.canceledJoin = null;
            this.cancelJoySeatJoin = true;
            boolean playerActivated = player.theItemInWorldManager
                .activateBlockOrUseItem(player, this.world, null, x, Y, z, 1, 0.5F, 1.0F, 0.5F);
            this.cancelJoySeatJoin = false;
            verifyCanceledJoin(EntitySit.class);
            require(playerActivated, "native player joy interaction succeeds despite seat join cancellation");
            playerSeat = (EntitySit) this.canceledJoin;
            this.fixtures.add(playerSeat);
            require(
                playerTile.getSitEntityId() == playerSeat.getEntityId(),
                "player joy interaction records the rejected seat runtime id like upstream");
            require(
                player.ridingEntity == playerSeat && playerSeat.riddenByEntity == player,
                "player remains mounted on the canceled seat instance like upstream");

            player.mountEntity(null);
            playerSeat.setDead();
            playerTile.setSitEntityId(-1);
            this.world.setBlockToAir(x, Y, z);

            this.world.setBlock(x, Y, z, ModBlocks.KEYBOARD, 0, 2);
            TileEntityJoy maidTile = (TileEntityJoy) this.world.getTileEntity(x, Y, z);
            require(maidTile != null, "maid join-cancel joy fixture exposes its tile");
            maid = maid(x + 0.5D, z + 2.5D);
            this.canceledJoin = null;
            this.cancelJoySeatJoin = true;
            boolean maidSat = keyboard.trySit(this.world, x, Y, z, maid);
            this.cancelJoySeatJoin = false;
            require(maidSat, "maid joy entry succeeds despite seat join cancellation");
            verifyCanceledJoin(EntitySit.class);
            maidSeat = (EntitySit) this.canceledJoin;
            this.fixtures.add(maidSeat);
            require(
                maidTile.getSitEntityId() == maidSeat.getEntityId(),
                "maid joy entry records the rejected seat runtime id like upstream");
            require(
                maid.ridingEntity == maidSeat && maidSeat.riddenByEntity == maid,
                "maid remains mounted on the canceled seat instance like upstream");
            maid.mountEntity(null);
            maidSeat.setDead();
            maidTile.setSitEntityId(-1);
            System.out.println(
                "DEDICATED_JOY_SEAT_CANCEL_JOIN_PASS cases=2 nativeJoinCancel=true player=true maid=true phantomMount=true");
        } finally {
            Entity canceledSeat = this.canceledJoin;
            this.cancelJoySeatJoin = false;
            this.canceledJoin = null;
            if (maid != null) maid.mountEntity(null);
            if (playerSeat != null) playerSeat.setDead();
            if (maidSeat != null) maidSeat.setDead();
            if (canceledSeat instanceof EntitySit entitySit) entitySit.setDead();
            player.mountEntity(null);
            if (previousVehicle != null && !previousVehicle.isDead) player.mountEntity(previousVehicle);
            player.setPosition(previousX, previousY, previousZ);
            player.rotationYaw = previousYaw;
            player.rotationPitch = previousPitch;
            player.setSneaking(previousSneaking);
            player.inventory.setInventorySlotContents(selectedSlot, previousHand);
            this.world.setBlockToAir(x, Y, z);
            for (int floorX = x - 2; floorX <= x + 2; floorX++)
                for (int floorZ = z - 2; floorZ <= z + 2; floorZ++) this.world.setBlockToAir(floorX, Y - 1, floorZ);
        }
    }

    private void extinguishMainhandOnly() {
        EntityMaid probe = new EntityMaid(this.world);
        probe.setFire(60);
        ItemStack unrelatedMain = new ItemStack(Items.stick);
        ItemStack offhandExtinguisher = new ItemStack(ModItems.EXTINGUISHER);
        probe.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, unrelatedMain);
        probe.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, offhandExtinguisher);

        EntityAIMaidExtinguish goal = new EntityAIMaidExtinguish(probe);
        require(!goal.shouldExecute(), "ordinary extinguishing task requires the upstream main-hand tool");
        require(!goal.continueExecuting(), "offhand extinguisher alone cannot keep ordinary extinguishing active");
        require(
            probe.getItemInHand(MaidInventory.MAIN_HAND) == unrelatedMain
                && probe.getItemInHand(MaidInventory.OFF_HAND) == offhandExtinguisher
                && offhandExtinguisher.getItemDamage() == 0,
            "offhand-only gate preserves both hand stacks and durability");
        require(!probe.isSwingInProgress && probe.isBurning(), "offhand-only gate does not launch or swing");
        System.out.println("DEDICATED_EXTINGUISH_MAINHAND_ONLY_PASS cases=1 offhandIgnored=true noSpawn=true");
        probe.setDead();
    }

    private void extinguishJoinHandReferences() {
        int joins = extinguishCapturedMain(false);
        System.out.println("DEDICATED_EXTINGUISH_JOIN_HANDS_CASE_PASS case=main-captured");
        joins += extinguishCapturedMain(true);
        System.out.println("DEDICATED_EXTINGUISH_JOIN_HANDS_CASE_PASS case=main-break-replaced");
        String[] attackCases = { "attack-extinguisher", "attack-empty", "attack-tool", "attack-broken-tool" };
        for (int index = 0; index < attackCases.length; index++) {
            joins += extinguishRereadOffhand(index);
            System.out.println("DEDICATED_EXTINGUISH_JOIN_HANDS_CASE_PASS case=" + attackCases[index]);
        }
        require(joins == 8, "six release hand-reference cases perform eight native canceled joins");
        System.out.println(
            "DEDICATED_EXTINGUISH_JOIN_HANDS_PASS cases=6 joinCallbacks=8 capturedMain=true rereadOffhand=true replacementPreserved=true nativeJoinCancel=true actualSocket=false");
    }

    private int extinguishCapturedMain(boolean breakSource) {
        final double x = 652.5D, z = 614.5D;
        floor(650, 655, 612, 617);
        EntityMaid probe = maid(x, z);
        EntityPlayerMP owner = player(this.world);
        // Full-pack player-join listeners use the real NetworkManager channel before world insertion returns.
        EmbeddedChannel ownerChannel = new EmbeddedChannel(owner.playerNetServerHandler.netManager);
        EntityWolf pet = new EntityWolf(this.world);
        ItemStack original = new ItemStack(ModItems.EXTINGUISHER);
        ItemStack replacement = new ItemStack(breakSource ? ModItems.EXTINGUISHER : Items.stick);
        if (breakSource) original.setItemDamage(original.getMaxDamage());
        try {
            owner.setPosition(x + 1.0D, Y, z);
            require(this.world.spawnEntityInWorld(owner), "extinguishing owner joins actual WorldServer lookup");
            this.fixtures.add(owner);
            probe.setMaidOwner(owner);
            require(probe.getOwner() == owner, "ordinary extinguishing resolves its native player owner");
            pet.setPosition(x + 1.0D, Y, z + 1.0D);
            require(this.world.spawnEntityInWorld(pet), "nearby burning tameable joins actual WorldServer query");
            this.fixtures.add(pet);
            owner.setFire(60);
            probe.setFire(60);
            pet.setFire(60);
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, original);
            EntityAIMaidExtinguish goal = new EntityAIMaidExtinguish(probe);
            require(goal.shouldExecute(), "captured main-hand case starts the actual ordinary extinguishing goal");
            beginExtinguishHandJoin(probe, MaidInventory.MAIN_HAND, original, replacement);
            goal.startExecuting();
            goal.updateTask();
            int joins = verifyExtinguishHandJoins(breakSource ? 1 : 3);
            require(
                probe.getItemInHand(MaidInventory.MAIN_HAND) == replacement && replacement.stackSize == 1
                    && replacement.getItemDamage() == 0,
                "native join replacement survives without consuming or clearing the current main-hand stack");
            require(
                breakSource ? original.stackSize == 0 : original.stackSize == 1 && original.getItemDamage() == 3,
                "all ordinary branches consume the original captured reference until that reference breaks");
            require(
                owner.isBurning() && probe.isBurning() && pet.isBurning() && probe.isSwingInProgress,
                "canceled native joins leave all fire unchanged but still swing the main hand");
            if (!breakSource) {
                EntityExtinguishingAgent first = this.extinguishJoinAttempts.get(0);
                require(
                    first.posX == owner.posX && first.posY == owner.posY && first.posZ == owner.posZ,
                    "captured main-hand owner branch attempts the owner position first");
                for (int index = 1; index < 3; index++) {
                    EntityExtinguishingAgent local = this.extinguishJoinAttempts.get(index);
                    require(
                        local.posX == probe.posX && local.posY == probe.posY && local.posZ == probe.posZ,
                        "captured main-hand self and nearby branches attempt the local position");
                }
            }
            goal.resetTask();
            return joins;
        } finally {
            clearExtinguishHandJoin();
            try {
                this.world.removeEntity(owner);
                this.world.removeEntity(pet);
                this.world.removeEntity(probe);
            } finally {
                closeExtinguishOwnerChannel(owner, ownerChannel);
            }
        }
    }

    private int extinguishRereadOffhand(int replacementKind) {
        EntityMaid probe = maid(664.5D, 614.5D);
        EntityBlaze target = new EntityBlaze(this.world);
        ItemStack original = new ItemStack(ModItems.EXTINGUISHER);
        original.setItemDamage(original.getMaxDamage());
        int originalDamage = original.getItemDamage();
        ItemStack replacement = switch (replacementKind) {
            case 0 -> new ItemStack(ModItems.EXTINGUISHER);
            case 1 -> null;
            default -> new ItemStack(Items.iron_pickaxe);
        };
        if (replacementKind == 3) replacement.setItemDamage(replacement.getMaxDamage());
        try {
            target.setPosition(665.5D, Y, 614.5D);
            target.forceSpawn = true;
            require(this.world.spawnEntityInWorld(target), "extra-attack fire-immune target joins actual WorldServer");
            this.fixtures.add(target);
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick));
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.OFF_HAND, original);
            TaskAttack task = new TaskAttack();
            require(task.hasExtraAttack(probe, target), "original offhand validates the actual extra-attack entry");
            beginExtinguishHandJoin(probe, MaidInventory.OFF_HAND, original, replacement);
            require(task.doExtraAttack(probe, target), "extra attack succeeds after its native join is canceled");
            int joins = verifyExtinguishHandJoins(1);
            require(
                original.stackSize == 1 && original.getItemDamage() == originalDamage,
                "extra attack does not damage or exhaust the original replaced offhand reference");
            if (replacementKind == 1) {
                require(probe.getItemInHand(MaidInventory.OFF_HAND) == null, "empty replacement remains empty");
            } else if (replacementKind == 3) {
                require(
                    replacement.stackSize == 0 && probe.getItemInHand(MaidInventory.OFF_HAND) == null,
                    "post-join ordinary tool receives its last damage and clears only its current hand reference");
            } else {
                require(
                    replacement.stackSize == 1 && replacement.getItemDamage() == 1
                        && probe.getItemInHand(MaidInventory.OFF_HAND) == replacement,
                    "extra attack re-reads and damages the current offhand even when it is an ordinary tool");
            }
            require(!probe.isSwingInProgress, "extra extinguishing attack adds no independent swing");
            return joins;
        } finally {
            clearExtinguishHandJoin();
            this.world.removeEntity(target);
            this.world.removeEntity(probe);
        }
    }

    private void beginExtinguishHandJoin(EntityMaid probe, int hand, ItemStack original, ItemStack replacement) {
        require(
            this.extinguishJoinMaid == null && this.extinguishJoinAttempts.isEmpty(),
            "native hand-reference join fixture starts without stale callbacks");
        this.extinguishJoinMaid = probe;
        this.extinguishJoinHand = hand;
        this.extinguishJoinOriginal = original;
        this.extinguishJoinReplacement = replacement;
    }

    private int verifyExtinguishHandJoins(int expected) {
        require(this.extinguishJoinAttempts.size() == expected, "actual native extinguishing join callback count");
        for (EntityExtinguishingAgent agent : this.extinguishJoinAttempts) {
            require(
                !agent.addedToChunk && !this.world.loadedEntityList.contains(agent)
                    && this.world.getEntityByID(agent.getEntityId()) != agent,
                "canceled native extinguishing joins remain outside world entity indexes");
        }
        return this.extinguishJoinAttempts.size();
    }

    private void clearExtinguishHandJoin() {
        this.extinguishJoinMaid = null;
        this.extinguishJoinOriginal = null;
        this.extinguishJoinReplacement = null;
        for (EntityExtinguishingAgent agent : this.extinguishJoinAttempts) agent.setDead();
        this.extinguishJoinAttempts.clear();
    }

    private void extinguishOwnerReach() {
        this.extinguishOwnerReachChecks = 0;
        extinguishOwnerReachCase(false);
        System.out.println(
            "DEDICATED_EXTINGUISH_OWNER_REACH_CASE_PASS case=exact-two distance=2.0 joins=0 damage=0 swing=false");
        extinguishOwnerReachCase(true);
        System.out.println(
            "DEDICATED_EXTINGUISH_OWNER_REACH_CASE_PASS case=inside-two distance=1.9 joins=1 damage=1 swing=true");
        require(this.extinguishOwnerReachChecks == 22, "complete strict owner reach assertion count");
        System.out.println(
            "DEDICATED_EXTINGUISH_OWNER_REACH_PASS cases=2 checks=22 joinCallbacks=1 strictTwoBlocks=true nativeJoinCancel=true actualSocket=false");
    }

    private void extinguishOwnerReachCase(boolean inside) {
        final double x = 674.5D, z = 623.5D;
        floor(673, 678, 622, 625);
        EntityMaid probe = maid(x, z);
        EntityPlayerMP owner = player(this.world);
        EmbeddedChannel ownerChannel = new EmbeddedChannel(owner.playerNetServerHandler.netManager);
        ItemStack tool = new ItemStack(ModItems.EXTINGUISHER);
        try {
            require(
                this.extinguishJoinMaid == null && this.extinguishJoinAttempts.isEmpty(),
                "owner reach fixture starts without a stale join listener or previous attempts");
            owner.setPosition(x + (inside ? 1.9D : 2.0D), Y, z);
            ownerReachCheck(this.world.spawnEntityInWorld(owner), "owner reach player joins native WorldServer lookup");
            this.fixtures.add(owner);
            probe.setMaidOwner(owner);
            ownerReachCheck(probe.getOwner() == owner, "owner reach goal resolves the actual native player");
            double distanceSq = probe.getDistanceSqToEntity(owner);
            ownerReachCheck(
                inside ? Math.abs(distanceSq - 3.61D) < 0.00000001D : distanceSq == 4.0D,
                "owner reach fixture is at its exact two-block boundary or 1.9-block inside control");
            owner.setFire(60);
            boolean localFire = false;
            for (Object candidate : this.world
                .getEntitiesWithinAABB(EntityTameable.class, probe.boundingBox.expand(2.0D, 1.0D, 2.0D))) {
                EntityTameable tameable = (EntityTameable) candidate;
                if (tameable.isEntityAlive() && tameable.isBurning()) localFire = true;
            }
            ownerReachCheck(!probe.isBurning() && !localFire, "only the native player owner needs extinguishing");
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, tool);
            EntityAIMaidExtinguish goal = new EntityAIMaidExtinguish(probe);
            ownerReachCheck(goal.shouldExecute(), "both owner reach fixtures start the actual extinguishing goal");
            ownerReachCheck(goal.continueExecuting(), "exact boundary still permits owner pursuit work");
            this.extinguishOwnerReachActive = true;
            goal.startExecuting();
            goal.updateTask();
            this.extinguishOwnerReachActive = false;
            ownerReachCheck(
                this.extinguishJoinAttempts.size() == (inside ? 1 : 0),
                "owner at exactly two blocks rejects a launch while the 1.9-block control attempts one native join");
            ownerReachCheck(
                probe.getItemInHand(MaidInventory.MAIN_HAND) == tool && tool.stackSize == 1
                    && tool.getItemDamage() == (inside ? 1 : 0),
                "strict owner reach preserves the tool at the boundary and consumes only the inside attempt");
            ownerReachCheck(probe.isSwingInProgress == inside, "only the strictly inside owner launch swings");
            ownerReachCheck(owner.isBurning(), "rejected or canceled owner launch leaves native fire unchanged");
            if (inside) {
                EntityExtinguishingAgent agent = this.extinguishJoinAttempts.get(0);
                ownerReachCheck(
                    agent.posX == owner.posX && agent.posY == owner.posY && agent.posZ == owner.posZ,
                    "strictly inside owner launch uses the owner position");
                ownerReachCheck(
                    !agent.addedToChunk && !this.world.loadedEntityList.contains(agent)
                        && this.world.getEntityByID(agent.getEntityId()) != agent,
                    "canceled inside control join remains outside the native world entity indexes");
            }
            goal.resetTask();
        } finally {
            this.extinguishOwnerReachActive = false;
            clearExtinguishHandJoin();
            try {
                this.world.removeEntity(owner);
                this.world.removeEntity(probe);
            } finally {
                closeExtinguishOwnerChannel(owner, ownerChannel);
            }
        }
    }

    private static void closeExtinguishOwnerChannel(EntityPlayerMP owner, EmbeddedChannel channel) {
        try {
            owner.closeContainer();
        } finally {
            try {
                channel.finish();
            } finally {
                try {
                    Object packet;
                    while ((packet = channel.readOutbound()) != null) ReferenceCountUtil.release(packet);
                    while ((packet = channel.readInbound()) != null) ReferenceCountUtil.release(packet);
                } finally {
                    channel.close();
                    owner.playerNetServerHandler = null;
                }
            }
        }
    }

    private void ownerReachCheck(boolean value, String message) {
        this.extinguishOwnerReachChecks++;
        require(value, message);
    }

    private EntitySit mountJoySeat(EntityMaid maid, int x, int z, String joyType) {
        EntitySit seat = new EntitySit(this.world, x + 0.5D, Y + 0.25D, z + 0.5D, joyType, x, Y, z);
        require(this.world.spawnEntityInWorld(seat), "spawn lifecycle control joy seat");
        this.fixtures.add(seat);
        maid.mountEntity(seat);
        require(maid.ridingEntity == seat && seat.riddenByEntity == maid, "native joy-seat relationship is mutual");
        return seat;
    }

    private void hurtAtJoy(EntityMaid maid, EntitySit seat) {
        float previousHealth = maid.getHealth();
        require(maid.attackEntityFrom(DamageSource.generic, 1.0F), "native damage reaches the seated maid");
        require(
            maid.getHealth() < previousHealth && maid.hurtTime > 0,
            "seated maid actually loses health and enters the native hurt window");
        advance(maid, 1);
        require(
            maid.getBrain()
                .getBaseActivity() == MaidActivity.PANIC
                && maid.getBrain()
                    .getNearestHostile() == null,
            "damage enters native PANIC without a hostile to flee");
        advanceSeat(seat, 20);
        require(
            maid.ridingEntity == seat && seat.riddenByEntity == maid && !seat.isDead,
            "hurt-only PANIC preserves an allowed day-schedule joy seat across its eligibility check");
    }

    private void advanceSeat(EntitySit seat, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            int before = seat.ticksExisted;
            this.world.updateEntityWithOptionalForce(seat, true);
            require(seat.ticksExisted > before, "native World update advances the joy seat");
        }
    }

    private void upstreamRound7Wiring() throws Exception {
        final int x = 616, z = 584;
        floor(x - 2, x + 8, z - 2, z + 6);
        EntityMaid collector = maid(x + 0.5D, z + 0.5D);
        collector.setPickupEnabled(true);
        collector.setPickupType(PickType.ALL);
        EntityArrow arrow = new EntityArrow(this.world);
        this.fixtures.add(arrow);
        NBTTagCompound arrowState = new NBTTagCompound();
        arrowState.setByte("pickup", (byte) 1);
        arrowState.setByte("shake", (byte) 0);
        arrowState.setByte("inGround", (byte) 0);
        arrow.readEntityFromNBT(arrowState);
        Method canPickup = EntityMaid.class.getMethod("canPickupArrow", EntityArrow.class);
        require(!(Boolean) canPickup.invoke(collector, arrow), "release pickup entry rejects a native flying arrow");
        arrowState.setByte("inGround", (byte) 1);
        arrow.readEntityFromNBT(arrowState);
        require((Boolean) canPickup.invoke(collector, arrow), "release pickup entry accepts a native embedded arrow");
        arrowState.setByte("inGround", (byte) 0);
        arrow.readEntityFromNBT(arrowState);
        require(!(Boolean) canPickup.invoke(collector, arrow), "returning to flight clears native pickup eligibility");

        ClassLoader loader = EntityMaid.class.getClassLoader();
        Class<?> avoidType = Class.forName(
            "com.github.tartaricacid.touhoulittlemaid.event.EntityJoinWorldEvent$MaidAvoidGoal",
            false,
            loader);
        Class<?> temptType = Class
            .forName("com.github.tartaricacid.touhoulittlemaid.entity.ai.goal.MaidTemptGoal", false, loader);
        Path release = DedicatedAcceptanceSmoke.localJarSource(EntityMaid.class);
        require(
            release.equals(DedicatedAcceptanceSmoke.localJarSource(avoidType))
                && release.equals(DedicatedAcceptanceSmoke.localJarSource(temptType)),
            "both injected AI classes come from the actual release JAR");
        EntityCreeper creeper = new EntityCreeper(this.world);
        creeper.setPosition(x + 4.5D, Y, z + 0.5D);
        EntityCow cow = new EntityCow(this.world);
        cow.setPosition(x + 4.5D, Y, z + 3.5D);
        this.fixtures.add(creeper);
        this.fixtures.add(cow);
        int temptPriority = -1;
        for (EntityAITasks.EntityAITaskEntry entry : cow.tasks.taskEntries) {
            if (entry.action instanceof EntityAITempt) {
                temptPriority = entry.priority;
                break;
            }
        }
        require(temptPriority >= 0, "actual cow retains its native player temptation goal");
        require(this.world.spawnEntityInWorld(creeper), "normal world spawn accepts the creeper");
        require(this.world.spawnEntityInWorld(cow), "normal world spawn accepts the cow");
        requireSingleGoal(creeper, avoidType, 1);
        requireSingleGoal(cow, temptType, temptPriority);
        MinecraftForge.EVENT_BUS.post(new EntityJoinWorldEvent(creeper, this.world));
        MinecraftForge.EVENT_BUS.post(new EntityJoinWorldEvent(cow, this.world));
        requireSingleGoal(creeper, avoidType, 1);
        requireSingleGoal(cow, temptType, temptPriority);
        System.out.println(
            "DEDICATED_UPSTREAM_ROUND7_WIRING_PASS arrowStates=flying/embedded creeperAvoid=1 cowTempt=1"
                + " avoidPriority=1 temptPriority="
                + temptPriority
                + " duplicateJoin=true releaseJar=true");
    }

    private void upstreamRound8Wiring() {
        final int x = 628, z = 584;
        floor(x - 2, x + 8, z - 2, z + 6);
        EntityMaid furnaceMaid = maid(x + 0.5D, z + 0.5D);
        furnaceMaid.setNoAi(true);
        BackpackFurnace furnace = furnaceMaid.getBackpackFurnace();
        furnace.setInventorySlotContents(0, new ItemStack(Blocks.sand));
        furnace.furnaceCookTime = 199;
        furnace.setInventorySlotContents(0, new ItemStack(Blocks.iron_ore));
        require(furnace.furnaceCookTime == 0, "release furnace resets a changed input");
        furnace.furnaceCookTime = 199;
        furnace.furnaceBurnTime = 1;
        furnace.updateEntity();
        require(
            furnace.furnaceCookTime == 197 && furnace.furnaceBurnTime == 0,
            "release furnace executes downgraded cooldown on the actual JVM");

        EntityMaid tankMaid = maid(x + 3.5D, z + 0.5D);
        tankMaid.setNoAi(true);
        tankMaid.setMaidBackpackId("tank_backpack");
        BackpackTank tank = tankMaid.getBackpackTank();
        tank.setInventorySlotContents(0, new ItemStack(Items.water_bucket));
        advance(tankMaid, 1);
        require(
            tank.getFluid() != null && tank.getFluid().amount == 1000 && tank.getStackInSlot(0) == null,
            "release production maid tick converts a water bucket");
        require(count(tankMaid, Items.bucket) == 1, "release tank returns its result to ordinary available inventory");

        EntityMaid guard = maid(x + 6.5D, z + 0.5D);
        guard.setNoAi(true);
        ItemStack fireProtection = new ItemStack(ModItems.FIRE_PROTECT_BAUBLE);
        guard.getBaubleInventory()
            .setInventorySlotContents(0, fireProtection);
        float health = guard.getHealth();
        guard.attackEntityFrom(DamageSource.inFire, 4.0F);
        require(
            guard.getHealth() == health && fireProtection.getItemDamage() == 1
                && guard.isPotionActive(Potion.fireResistance),
            "release accepted injury applies one complete fire response");
        guard.attackEntityFrom(DamageSource.inFire, 4.0F);
        require(fireProtection.getItemDamage() == 1, "release fire immunity avoids repeated protection consumption");
        System.out.println(
            "DEDICATED_UPSTREAM_ROUND8_WIRING_PASS furnaceInput=true furnaceCooldown=true"
                + " tankNativeTick=true tankResult=true fireResponse=true immunity=true");
    }

    private void upstreamRound10Wiring() {
        final int x = 644, z = 584;
        floor(x - 2, x + 6, z - 2, z + 2);
        EntityPlayerMP owner = player(this.world);
        owner.setPosition(x - 0.5D, Y, z + 0.5D);
        // Keep EntityPlayerMP#openGui intact: FML resolves the registered handler and installs the native container.
        // The local channel gives FML a valid connection object; this is not an actual socket/client assertion.
        EmbeddedChannel channel = new EmbeddedChannel(owner.playerNetServerHandler.netManager);
        this.fixtures.add(owner);
        try {
            require(owner.getClass() == EntityPlayerMP.class, "round 10 uses the actual server player GUI entry");
            require(this.world.spawnEntityInWorld(owner), "spawn release GUI owner in the dedicated world");
            EntityMaid maid = maid(x + 0.5D, z + 0.5D);
            maid.setMaidOwner(owner);
            maid.setSchedule(MaidSchedule.ALL);
            maid.setPickupEnabled(false);
            final int[] guiSensors = { 0 };
            maid.getBrain()
                .addSensor(1, entity -> ++guiSensors[0]);
            CountingGoal guiGoal = new CountingGoal();
            maid.tasks.addTask(0, guiGoal);
            require(
                maid.addedToChunk && this.world.checkChunksExist(x - 32, 0, z - 32, x + 32, 0, z + 32),
                "release GUI fixture satisfies the native World update chunk gate");
            advance(maid, 6);
            require(guiSensors[0] > 0 && guiGoal.updates > 0, "release GUI fixture starts with live Brain and goals");
            owner.inventory.setInventorySlotContents(0, null);
            setOpenPath(maid, x, z);
            require(owner.interactWith(maid), "release awake owner interaction is handled");
            require(
                owner.openContainer.getClass() == MaidContainer.class
                    && ((MaidContainer) owner.openContainer).getMaid() == maid
                    && owner.openContainer.canInteractWith(owner),
                "registered FML GUI handler creates the actual maid main container");
            require(
                maid.getNavigator()
                    .noPath(),
                "release main opening clears the pre-existing native path");
            require(owner.openContainer.windowId > 0, "FML assigns a real container window id");
            Container main = owner.openContainer;
            int headSlot = -1;
            for (int i = 0; i < main.inventorySlots.size(); i++) {
                var slot = main.inventorySlots.get(i);
                if (slot.inventory == maid.getMaidInventory() && slot.getSlotIndex() == MaidInventory.HEAD)
                    headSlot = i;
            }
            require(headSlot >= 0, "release registered main container exposes the actual maid head slot");
            ItemStack pumpkins = new ItemStack(Blocks.pumpkin, 3);
            pumpkins.setStackDisplayName("DedicatedRound12Head");
            owner.inventory.setInventorySlotContents(0, pumpkins);
            main.slotClick(headSlot, 0, 2, owner);
            ItemStack worn = maid.getMaidInventory()
                .getStackInSlot(MaidInventory.HEAD);
            ItemStack remaining = owner.inventory.getStackInSlot(0);
            require(
                worn != null && worn.stackSize == 1
                    && remaining != null
                    && remaining.stackSize == 2
                    && "DedicatedRound12Head".equals(worn.getDisplayName())
                    && ItemStack.areItemStackTagsEqual(worn, remaining),
                "release hotbar key equips one Forge-valid pumpkin and preserves named remainder");
            ItemStack expectedWorn = worn.copy();
            owner.inventory.setInventorySlotContents(9, remaining);
            owner.inventory.setInventorySlotContents(0, null);
            main.slotClick(headSlot, 0, 2, owner);
            require(
                maid.getMaidInventory()
                    .getStackInSlot(MaidInventory.HEAD) == null
                    && ItemStack.areItemStacksEqual(expectedWorn, owner.inventory.getStackInSlot(0))
                    && owner.inventory.getStackInSlot(9).stackSize == 2,
                "release hotbar key extracts the exact named head item without losing remainder");
            owner.inventory.setInventorySlotContents(0, null);
            owner.inventory.setInventorySlotContents(9, null);
            int beforeSensors = guiSensors[0], beforeGoals = guiGoal.updates;
            advance(maid, 6);
            require(
                maid.isMaidGuiOpen() && guiSensors[0] == beforeSensors && guiGoal.updates == beforeGoals,
                "release native main window pauses Brain sensors and behavior selectors for its full lifetime");
            owner.closeContainer();
            require(!maid.isMaidGuiOpen(), "release native close immediately releases GUI pause");
            advance(maid, 6);
            require(
                guiSensors[0] > beforeSensors && guiGoal.updates > beforeGoals,
                "release Brain sensors and native goals naturally resume after closing");

            maid.setMaidBackpackId("furnace_backpack");
            var furnace = maid.getBackpackFurnace();
            furnace.furnaceBurnTime = 80;
            furnace.currentItemBurnTime = 160;
            furnace.furnaceCookTime = 50;
            setOpenPath(maid, x, z);
            require(owner.interactWith(maid), "release equipped-backpack interaction is handled");
            require(
                owner.openContainer instanceof MaidBackpackContainer backpack && backpack.getMaid() == maid
                    && "furnace_backpack".equals(backpack.getBackpackId())
                    && backpack.canInteractWith(owner),
                "registered FML GUI handler selects the equipped furnace backpack");
            MaidBackpackContainer furnaceContainer = (MaidBackpackContainer) owner.openContainer;
            furnaceFuelSlots(furnaceContainer, owner, furnace);
            require(
                furnaceContainer.getFlame() == 7 && furnaceContainer.getCooking() == 6,
                "dedicated FML opening synchronizes lit furnace progress without client-only native methods");
            furnace.currentItemBurnTime = 0;
            furnaceContainer.detectAndSendChanges();
            require(
                furnaceContainer.getFlame() == 6 && furnace.currentItemBurnTime == 0,
                "dedicated flame uses the native 200-tick zero-duration fallback without mutating fuel");
            furnace.furnaceBurnTime = 0;
            furnace.furnaceCookTime = 0;
            furnaceContainer.detectAndSendChanges();
            require(
                furnaceContainer.getFlame() == 0 && furnaceContainer.getCooking() == 0,
                "dedicated furnace progress clears when no longer burning or cooking");
            require(
                owner.openContainer != main && owner.openContainer.windowId != main.windowId
                    && maid.getNavigator()
                        .noPath(),
                "FML furnace opening installs a new window and clears its old path");
            beforeSensors = guiSensors[0];
            beforeGoals = guiGoal.updates;
            furnace.setInventorySlotContents(0, new ItemStack(Blocks.iron_ore, 4));
            furnace.furnaceBurnTime = furnace.currentItemBurnTime = 400;
            advance(maid, 8);
            require(
                maid.isMaidGuiOpen() && guiSensors[0] == beforeSensors && guiGoal.updates == beforeGoals,
                "release furnace window also pauses Brain sensors and native goals");
            require(
                furnace.furnaceCookTime == 8 && furnace.furnaceBurnTime == 392,
                "release furnace continues its native cook and burn ticks while the Brain is paused");
            owner.closeContainer();

            maid.openMaidGui(owner, MaidGuiHandler.MAID_CONFIG);
            require(maid.isMaidGuiOpen(), "release maid config opens before sleeping invalidates it");
            require(owner.openContainer.canInteractWith(owner), "release config is valid immediately before sleeping");
            EntitySit bed = new EntitySit(this.world, x + 0.5D, Y + 0.82D, z + 0.5D, EntitySit.MAID_BED, x, Y, z);
            this.fixtures.add(bed);
            require(this.world.spawnEntityInWorld(bed), "spawn actual release bed-seat entity");
            maid.mountEntity(bed);
            require(maid.isSleeping(), "production bed-seat state activates sleeping gate");
            require(
                !owner.openContainer.canInteractWith(owner),
                "release sleep invalidates an already open maid window");
            owner.onUpdate();
            require(
                owner.openContainer == owner.inventoryContainer && !maid.isMaidGuiOpen(),
                "release native player tick closes the sleeping window and releases pause");
            ItemStack stored = new ItemStack(Items.diamond, 3);
            stored.setTagCompound(new NBTTagCompound());
            stored.getTagCompound()
                .setString("DedicatedRound10", "sleep-preserves-nbt");
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, stored);
            ItemStack expected = stored.copy();
            Container before = owner.openContainer;
            PathEntity sleepingPath = setOpenPath(maid, x, z);
            require(owner.interactWith(maid), "release sleeping interaction is consumed");
            require(owner.openContainer == before, "sleeping owner interaction does not replace the native container");
            for (int tab : new int[] { MaidGuiHandler.MAIN, MaidGuiHandler.BACKPACK, MaidGuiHandler.BAUBLE,
                MaidGuiHandler.TASK_CONFIG, MaidGuiHandler.MAID_CONFIG }) {
                maid.openMaidGui(owner, tab);
                require(owner.openContainer == before, "release sleeping gate rejects GUI tab " + tab);
            }
            require(
                maid.getNavigator()
                    .getPath() == sleepingPath,
                "release sleeping rejection does not clear navigation");
            require(
                ItemStack.areItemStacksEqual(
                    expected,
                    maid.getMaidInventory()
                        .getStackInSlot(MaidInventory.EQUIPMENT_SLOTS)),
                "sleeping rejection preserves inventory count and exact NBT");
            owner.setSneaking(true);
            require(owner.interactWith(maid), "release sleeping sneak interaction is handled");
            require(!maid.isSleeping() && maid.ridingEntity == null, "sneaking still leaves the production bed seat");
            owner.setSneaking(false);
            setOpenPath(maid, x, z);
            require(owner.interactWith(maid), "release owner can open after leaving bed");
            require(
                owner.openContainer instanceof MaidBackpackContainer backpack
                    && "furnace_backpack".equals(backpack.getBackpackId())
                    && maid.getNavigator()
                        .noPath(),
                "FML reopens the furnace provider and stops navigation after waking");
            owner.closeContainer();

            String ordinaryName = StatCollector.translateToLocal("item.touhou_little_maid.chair.name")
                .trim();
            require(!ordinaryName.isEmpty(), "dedicated ordinary chair name is nonempty");
            for (String model : new String[] { ItemChair.DEFAULT_MODEL_ID, "dedicated_round10:missing" }) {
                ItemStack chair = ItemChair
                    .setData(new ItemStack(ModItems.CHAIR), new ItemChair.Data(model, 0.0F, true, false));
                String name = ModItems.CHAIR.getItemStackDisplayName(chair);
                require(
                    name != null && name.equals(ordinaryName),
                    "actual dedicated item naming keeps the common fallback without client model classes: " + model);
            }
            System.out.println(
                "DEDICATED_UPSTREAM_ROUND10_WIRING_PASS nativePlayer=true registeredFmlGui=true main/furnace=true"
                    + " openStopsPath=true sleepGate=true inventoryNbt=true sneakWake=true chairCommonName=true"
                    + " furnaceProgress=true zeroFuelFallback=true actualSocket=false");
            System.out.println(
                "DEDICATED_UPSTREAM_ROUND11_GUI_PASS nativePlayer=true brainSensors=true behaviorSelectors=true"
                    + " resume=true furnaceTicks=true sleepCloses=true actualSocket=false");
            System.out.println(
                "DEDICATED_UPSTREAM_ROUND12_ARMOR_PASS registeredFmlGui=true nativeHotbar=true forgeHead=true"
                    + " singleItem=true nbt=true conservation=true");
        } finally {
            owner.setSneaking(false);
            owner.closeContainer();
            channel.finish();
        }
    }

    private static PathEntity setOpenPath(EntityMaid maid, int x, int z) {
        PathEntity path = new PathEntity(new PathPoint[] { new PathPoint(x + 1, Y, z), new PathPoint(x + 4, Y, z) });
        require(
            maid.getNavigator()
                .setPath(path, EntityMaid.TASK_SPEED)
                && !maid.getNavigator()
                    .noPath(),
            "native unfinished path exists before release GUI entry");
        // Native setPath may retain the old instance when both paths have identical points.
        return maid.getNavigator()
            .getPath();
    }

    private static void furnaceFuelSlots(MaidBackpackContainer menu, EntityPlayerMP owner, BackpackFurnace furnace) {
        int fuelSlot = -1;
        for (int i = 0; i < menu.inventorySlots.size(); i++) {
            var slot = menu.inventorySlots.get(i);
            if (slot.inventory == furnace && slot.getSlotIndex() == 1) fuelSlot = i;
        }
        require(fuelSlot >= 0, "release furnace fuel slot is the production native inventory slot");
        ItemStack buckets = new ItemStack(Items.bucket, 16);
        buckets.setStackDisplayName("DedicatedFuelBuckets");
        owner.inventory.setItemStack(buckets.copy());
        menu.slotClick(fuelSlot, 0, 0, owner);
        ItemStack placed = furnace.getStackInSlot(1);
        ItemStack carried = owner.inventory.getItemStack();
        require(
            placed != null && placed.getItem() == Items.bucket
                && placed.stackSize == 1
                && carried != null
                && carried.stackSize == 15
                && ItemStack.areItemStackTagsEqual(placed, carried),
            "release native cursor click accepts exactly one named empty bucket");
        furnace.setInventorySlotContents(1, null);
        ItemStack coal = new ItemStack(Items.coal, 64);
        coal.setStackDisplayName("DedicatedFuelCoal");
        owner.inventory.setInventorySlotContents(9, coal.copy());
        menu.slotClick(0, 0, 1, owner);
        require(
            ItemStack.areItemStacksEqual(furnace.getStackInSlot(1), coal) && owner.inventory.getStackInSlot(9) == null
                && owner.inventory.getItemStack() == carried,
            "release native shift uses incoming coal limit while cursor still carries buckets");
        owner.inventory.setInventorySlotContents(0, buckets.copy());
        menu.slotClick(fuelSlot, 0, 2, owner);
        require(
            ItemStack.areItemStacksEqual(placed, furnace.getStackInSlot(1))
                && owner.inventory.getStackInSlot(0).stackSize == 15
                && ItemStack.areItemStackTagsEqual(buckets, owner.inventory.getStackInSlot(0)),
            "release native number key replaces coal with only one named empty bucket");
        int returnedCoal = 0;
        for (ItemStack stack : owner.inventory.mainInventory)
            if (stack != null && stack.getItem() == Items.coal && ItemStack.areItemStackTagsEqual(stack, coal))
                returnedCoal += stack.stackSize;
        require(returnedCoal == 64, "release fuel hotbar swap returns all old fuel once");
        owner.inventory.setItemStack(null);
        owner.inventory.setInventorySlotContents(0, null);
        for (int i = 0; i < owner.inventory.mainInventory.length; i++) {
            ItemStack stack = owner.inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == Items.coal && ItemStack.areItemStackTagsEqual(stack, coal))
                owner.inventory.setInventorySlotContents(i, null);
        }
        furnace.setInventorySlotContents(1, null);
        System.out.println(
            "DEDICATED_FURNACE_FUEL_SLOT_PASS nativeSlotClick=true cursor=true shift=true hotbar=true bucketLimit=1 coalLimit=64 nbt=true actualSocket=false");
    }

    private static void requireSingleGoal(EntityCreature entity, Class<?> type, int priority) {
        int count = 0;
        for (EntityAITasks.EntityAITaskEntry entry : entity.tasks.taskEntries) {
            if (type.isInstance(entry.action)) {
                ++count;
                require(entry.priority == priority, "release goal keeps the expected priority: " + type.getName());
            }
        }
        require(count == 1, "exactly one release goal after world join: " + type.getName() + " count=" + count);
    }

    private boolean place(int x, int z) {
        return this.player.theItemInWorldManager.activateBlockOrUseItem(
            this.player,
            this.world,
            this.player.getHeldItem(),
            x,
            Y - 1,
            z,
            1,
            0.5F,
            1.0F,
            0.5F);
    }

    private List<EntityItem> drops(int x, int z, Item item) {
        List<EntityItem> result = new ArrayList<>();
        for (EntityItem entity : this.world.getEntitiesWithinAABB(
            EntityItem.class,
            AxisAlignedBB.getBoundingBox(x - 5, Y - 3, z - 5, x + 6, Y + 4, z + 6))) {
            if (!entity.isDead && entity.getEntityItem()
                .getItem() == item) result.add(entity);
        }
        return result;
    }

    private EntityMaid maid(double x, double z) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.setPosition(x, Y, z);
        maid.onGround = true;
        maid.setTamed(true);
        maid.setFavorability(64);
        maid.setSchedule(MaidSchedule.DAY);
        maid.forceSpawn = true;
        require(this.world.spawnEntityInWorld(maid), "spawn actual release maid");
        this.fixtures.add(maid);
        return maid;
    }

    private void advance(EntityMaid maid, int ticks) {
        for (int i = 0; i < ticks; i++) {
            int previous = maid.ticksExisted;
            this.world.updateEntityWithOptionalForce(maid, true);
            require(maid.ticksExisted > previous && !maid.isDead, "native dedicated world entity update actually ran");
            this.nativeUpdates++;
        }
    }

    private static int count(EntityMaid maid, Item item) {
        int total = 0;
        for (int slot = 0; slot < maid.getMaidInventory()
            .getSizeInventory(); slot++) {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) total += stack.stackSize;
        }
        return total;
    }

    private static int execute(Sender sender, EntityMaid maid, String command) {
        return MinecraftServer.getServer()
            .getCommandManager()
            .executeCommand(sender, "tlm maid " + maid.getEntityId() + " " + command);
    }

    private static EntityPlayerMP player(WorldServer world) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "DedicatedBehavior"),
            new ItemInWorldManager(world));
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        player.inventory.currentItem = 0;
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        return player;
    }

    private static void require(boolean value, String message) {
        DedicatedAcceptanceSmoke.require(value, message);
    }

    private static final class CountingGoal extends EntityAIBase {

        private int updates;
        private int resets;

        @Override
        public boolean shouldExecute() {
            return true;
        }

        @Override
        public void updateTask() {
            this.updates++;
        }

        @Override
        public void resetTask() {
            this.resets++;
        }
    }

    private static final class Sender implements ICommandSender {

        private final World world;
        private final boolean permitted;

        private Sender(World world, boolean permitted) {
            this.world = world;
            this.permitted = permitted;
        }

        @Override
        public String getCommandSenderName() {
            return "DedicatedBehavior";
        }

        @Override
        public IChatComponent func_145748_c_() {
            return new ChatComponentText(getCommandSenderName());
        }

        @Override
        public void addChatMessage(IChatComponent message) {}

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return this.permitted && level <= 2;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(520, Y, 548);
        }

        @Override
        public World getEntityWorld() {
            return this.world;
        }
    }
}
