package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidDeathEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native dedicated-server interactions, inventory transfers, portal entry and accepted/cancelled deaths. */
@Mod(
    modid = "tlm_maid_entity_parity_smoke",
    name = "Maid entity parity smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidEntityParitySmoke {

    private int ticks;
    private int assertions;
    private boolean done;
    private TrackingPlayer cancelTossFor;
    private boolean cancelItemJoin;
    private EntityMaid cancelMaidDeath;
    private EntityMaid cancelForgeDeath;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) {
            return;
        }
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            for (int x = 1; x <= 4; x++) {
                for (int z = 1; z <= 4; z++) {
                    world.theChunkProviderServer.loadChunk(x, z);
                }
            }
            TrackingPlayer owner = player(world, "EntityParityOwner");
            checkTombstones(world, owner);
            checkPortals(world, owner);
            checkDeathMessages(world, owner);
            System.out.println(
                "MAID_ENTITY_PARITY_PASS assertions=" + this.assertions
                    + " tombstone=atomic/forced/partial/cancelled portal=same-world/dead/unloaded death=default/on/off/cancelled/offline");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_ENTITY_PARITY_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void checkTombstones(WorldServer world, TrackingPlayer owner) {
        Item stone = Item.getItemFromBlock(Blocks.stone);
        fillInventory(owner, false);
        EntityTombstone enough = grave(world, owner, new ItemStack(stone, 64));
        int beforeDrops = dropped(world, stone);
        check(owner.interactWith(enough), "native player interaction handles a grave");
        check(enough.isDead && stored(owner, stone) == 64, "enough space transfers the entire grave");
        check(dropped(world, stone) == beforeDrops, "normal extraction does not scatter items");

        fillInventory(owner, true);
        owner.messages.clear();
        EntityTombstone full = grave(world, owner, new ItemStack(stone, 64));
        owner.interactWith(full);
        check(!full.isDead && full.getItems()[0].stackSize == 64, "full inventory leaves the grave intact");
        check(
            owner.messages.size() == 2 && dropped(world, stone) == beforeDrops,
            "full inventory explains refusal without drops");

        owner.inventory.setInventorySlotContents(0, null);
        full.getItems()[1] = new ItemStack(Item.getItemFromBlock(Blocks.cobblestone), 64);
        owner.interactWith(full);
        check(
            !full.isDead && owner.inventory.getStackInSlot(0) == null,
            "different grave stacks cannot reserve the same free inventory slot");
        full.setDead();

        fillInventory(owner, true);
        owner.setSneaking(true);
        EntityTombstone forced = grave(world, owner, new ItemStack(stone, 64));
        owner.interactWith(forced);
        check(forced.isDead && dropped(world, stone) - beforeDrops == 64, "sneaking forces extraction as world drops");

        fillInventory(owner, true);
        owner.inventory.setInventorySlotContents(0, new ItemStack(stone, 63));
        int partialDrops = dropped(world, stone);
        EntityTombstone partial = grave(world, owner, new ItemStack(stone, 64));
        owner.interactWith(partial);
        check(
            partial.isDead && stored(owner, stone) == 64 && dropped(world, stone) - partialDrops == 63,
            "partial native merge conserves the remaining 63 items as drops");

        fillInventory(owner, true);
        owner.inventory.setInventorySlotContents(0, new ItemStack(stone, 63));
        ItemStack tagged = new ItemStack(stone, 64);
        NBTTagCompound data = new NBTTagCompound();
        data.setString("ParityPayload", "kept-on-cancel");
        tagged.setTagCompound(data);
        owner.inventory.getStackInSlot(0)
            .setTagCompound((NBTTagCompound) data.copy());
        EntityTombstone cancelled = grave(world, owner, tagged);
        int cancelledDrops = dropped(world, stone);
        this.cancelTossFor = owner;
        owner.interactWith(cancelled);
        check(
            !cancelled.isDead && cancelled.getItems()[0].stackSize == 63 && stored(owner, stone) == 64,
            "cancelled forced drop retains exactly the unmerged remainder");
        check(
            dropped(world, stone) == cancelledDrops && "kept-on-cancel".equals(
                cancelled.getItems()[0].getTagCompound()
                    .getString("ParityPayload")),
            "cancelled remainder keeps NBT and creates no world items");
        this.cancelTossFor = null;
        owner.interactWith(cancelled);
        check(
            cancelled.isDead && dropped(world, stone) - cancelledDrops == 63,
            "retry after cancellation extracts the remainder once");
        fillInventory(owner, true);
        EntityTombstone cancelledJoin = grave(world, owner, new ItemStack(stone, 64));
        int joinedDrops = dropped(world, stone);
        this.cancelItemJoin = true;
        owner.interactWith(cancelledJoin);
        this.cancelItemJoin = false;
        check(
            !cancelledJoin.isDead && cancelledJoin.getItems()[0].stackSize == 64
                && dropped(world, stone) == joinedDrops,
            "cancelled EntityJoinWorldEvent keeps the forced drop in the grave");
        owner.interactWith(cancelledJoin);
        check(
            cancelledJoin.isDead && dropped(world, stone) - joinedDrops == 64,
            "retry after rejected entity creation extracts the stack once");
        owner.setSneaking(false);
    }

    private void checkPortals(WorldServer world, TrackingPlayer owner) {
        EntityMaid maid = maid(world, owner, 48.5D, 4.0D, 48.5D);
        UUID identity = maid.getUniqueID();
        int entityId = maid.getEntityId();
        maid.getRNG()
            .setSeed(2L);
        double oldX = maid.posX;
        double oldZ = maid.posZ;
        maid.travelToDimension(-1);
        check(
            maid.worldObj == world && maid.dimension == 0
                && !maid.isDead
                && identity.equals(maid.getUniqueID())
                && maid.getEntityId() == entityId,
            "nether dimension entry keeps the same living entity and world");
        check(maid.posX != oldX || maid.posZ != oldZ, "portal entry performs local avoidance on safe flat ground");
        check(
            world.getCollidingBoundingBoxes(maid, maid.boundingBox)
                .isEmpty() && !world.isAnyLiquid(maid.boundingBox),
            "local avoidance uses a dry collision-free destination");
        int floorY = MathHelper.floor_double(maid.boundingBox.minY);
        check(
            world.getBlock(MathHelper.floor_double(maid.posX), floorY - 1, MathHelper.floor_double(maid.posZ))
                .getMaterial()
                .blocksMovement(),
            "local avoidance has a supporting floor");
        maid.travelToDimension(1);
        check(
            maid.worldObj == world && identity.equals(maid.getUniqueID()) && !maid.isDead,
            "end dimension entry is blocked as well");

        EntityMaid unloaded = new EntityMaid(world);
        unloaded.setPosition(1000000.5D, 128.0D, 1000000.5D);
        UUID unloadedId = unloaded.getUniqueID();
        unloaded.travelToDimension(-1);
        check(
            unloaded.worldObj == world && unloaded.posX == 1000000.5D
                && unloaded.posY == 128.0D
                && unloadedId.equals(unloaded.getUniqueID())
                && !unloaded.isDead,
            "no loaded destination keeps the maid in place without changing worlds");
        maid.setDead();
        double deadX = maid.posX;
        double deadY = maid.posY;
        double deadZ = maid.posZ;
        maid.travelToDimension(-1);
        check(
            maid.posX == deadX && maid.posY == deadY && maid.posZ == deadZ,
            "dead entities are not locally teleported");
    }

    private void checkDeathMessages(WorldServer world, TrackingPlayer owner) {
        check(
            !world.getGameRules()
                .hasRule("showDeathMessages"),
            "native 1.7.10 lacks the modern death-message rule");
        owner.messages.clear();
        EntityMaid defaultRule = maid(world, owner, 32.25D, 80.75D, 33.75D);
        defaultRule.setSkinId("touhou_little_maid:parity_model");
        defaultRule.attackEntityFrom(DamageSource.outOfWorld, 1000.0F);
        check(
            defaultRule.getHealth() <= 0 && countPositionMessages(owner) == 1,
            "absent modern rule preserves the enabled default for confirmed death");
        check(
            owner.messages.contains("[name:\"parity_model\", x:32, y:80, z:33, dim:0]"),
            "death notification contains the model path, floored coordinates and numeric dimension");

        world.getGameRules()
            .setOrCreateGameRule("showDeathMessages", "false");
        owner.messages.clear();
        maid(world, owner, 34.5D, 80.0D, 33.5D).attackEntityFrom(DamageSource.outOfWorld, 1000.0F);
        check(countPositionMessages(owner) == 0, "explicitly disabled death messages suppress the notification");

        world.getGameRules()
            .setOrCreateGameRule("showDeathMessages", "true");
        owner.messages.clear();
        EntityMaid enabled = maid(world, owner, 35.5D, 80.0D, 33.5D);
        enabled.attackEntityFrom(DamageSource.outOfWorld, 1000.0F);
        check(countPositionMessages(owner) == 1, "enabled death messages notify the online owner");
        enabled.onDeath(DamageSource.outOfWorld);
        check(countPositionMessages(owner) == 1, "repeated death callback does not notify twice");

        owner.messages.clear();
        this.cancelMaidDeath = maid(world, owner, 36.5D, 80.0D, 33.5D);
        this.cancelMaidDeath.attackEntityFrom(DamageSource.outOfWorld, 1000.0F);
        check(
            this.cancelMaidDeath.getHealth() > 0 && countPositionMessages(owner) == 0,
            "cancelled maid death neither dies nor sends a death position");
        this.cancelMaidDeath = null;

        owner.messages.clear();
        this.cancelForgeDeath = maid(world, owner, 37.5D, 80.0D, 33.5D);
        this.cancelForgeDeath.attackEntityFrom(DamageSource.outOfWorld, 1000.0F);
        check(
            this.cancelForgeDeath.getHealth() > 0 && countPositionMessages(owner) == 0,
            "cancelled native Forge death neither dies nor sends a death position");
        this.cancelForgeDeath = null;

        EntityMaid offline = maid(world, owner, 38.5D, 80.0D, 33.5D);
        offline.func_152115_b(
            UUID.randomUUID()
                .toString());
        owner.messages.clear();
        offline.attackEntityFrom(DamageSource.outOfWorld, 1000.0F);
        check(
            offline.getHealth() <= 0 && countPositionMessages(owner) == 0,
            "offline ownership does not notify a different online player");
    }

    @SubscribeEvent
    public void cancelItemJoin(EntityJoinWorldEvent event) {
        if (this.cancelItemJoin && event.entity instanceof EntityItem) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void cancelToss(ItemTossEvent event) {
        if (event.player == this.cancelTossFor) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void cancelMaidDeath(MaidDeathEvent event) {
        if (event.getMaid() == this.cancelMaidDeath) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void cancelForgeDeath(LivingDeathEvent event) {
        if (event.entityLiving == this.cancelForgeDeath) {
            event.setCanceled(true);
        }
    }

    private EntityTombstone grave(WorldServer world, TrackingPlayer owner, ItemStack stack) {
        EntityTombstone grave = new EntityTombstone(
            world,
            owner.getUniqueID()
                .toString(),
            33.5D,
            80.0D,
            33.5D);
        grave.insertItem(stack);
        check(world.spawnEntityInWorld(grave), "spawn a native tombstone");
        return grave;
    }

    private EntityMaid maid(WorldServer world, TrackingPlayer owner, double x, double y, double z) {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x, y, z);
        maid.setMaidOwner(owner);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        check(world.spawnEntityInWorld(maid), "spawn a native maid");
        return maid;
    }

    private static void fillInventory(TrackingPlayer player, boolean full) {
        for (int slot = 0; slot < player.inventory.mainInventory.length; slot++) {
            player.inventory.setInventorySlotContents(slot, full ? new ItemStack(Blocks.dirt, 64) : null);
        }
    }

    private static int stored(TrackingPlayer player, Item item) {
        int count = 0;
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static int dropped(WorldServer world, Item item) {
        int count = 0;
        for (Object entry : world.loadedEntityList) {
            if (entry instanceof EntityItem) {
                EntityItem entity = (EntityItem) entry;
                if (!entity.isDead && entity.getEntityItem()
                    .getItem() == item) {
                    count += entity.getEntityItem().stackSize;
                }
            }
        }
        return count;
    }

    private static int countPositionMessages(TrackingPlayer owner) {
        int count = 0;
        for (String message : owner.messages) {
            if (message.startsWith("[name:\"")) {
                count++;
            }
        }
        return count;
    }

    private TrackingPlayer player(WorldServer world, String name) {
        MinecraftServer server = MinecraftServer.getServer();
        TrackingPlayer player = new TrackingPlayer(
            server,
            world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(world));
        player.setPosition(33.5D, 80.0D, 32.5D);
        player.playerNetServerHandler = new net.minecraft.network.NetHandlerPlayServer(
            server,
            new NetworkManager(false),
            player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        check(world.spawnEntityInWorld(player), "register the online owner in the native world");
        return player;
    }

    private void check(boolean condition, String message) {
        this.assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write entity parity smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private final List<String> messages = new ArrayList<String>();

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void addChatMessage(IChatComponent message) {
            this.messages.add(message.getUnformattedText());
        }
    }
}
