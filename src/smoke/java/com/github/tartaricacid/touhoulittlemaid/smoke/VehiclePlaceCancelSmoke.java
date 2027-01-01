package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.item.AbstractEntityFromItem;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Actual block-use routing exercises vehicle items after native Forge join cancellation. */
@Mod(
    modid = "tlm_vehicle_place_cancel_smoke",
    name = "Vehicle placement cancellation smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class VehiclePlaceCancelSmoke {

    private WorldServer world;
    private EntityPlayerMP player;
    private ItemStack source;
    private AbstractEntityFromItem joined;
    private int ticks, scenarios, checks, interactions, joins;
    private boolean active, cancelJoin, cancelInteraction, done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (!active || event.world != world
            || !(event.entity instanceof EntityChair || event.entity instanceof EntityBroom)) return;
        ++joins;
        joined = (AbstractEntityFromItem) event.entity;
        if (cancelJoin) event.setCanceled(true);
    }

    @SubscribeEvent
    public void interact(PlayerInteractEvent event) {
        if (!active || event.entityPlayer != player || event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK)
            return;
        ++interactions;
        if (cancelInteraction) event.setCanceled(true);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            prepare();
            for (boolean canceled : new boolean[] { false, true }) {
                for (boolean broom : new boolean[] { false, true }) {
                    for (boolean creative : new boolean[] { false, true }) {
                        for (boolean named : new boolean[] { false, true }) {
                            place(broom, creative, named, canceled);
                        }
                    }
                }
            }
            for (boolean broom : new boolean[] { false, true }) blockInteractionCanceled(broom);
            require(scenarios == 18, "all vehicle placement cancellation cases completed");
            installChair(false, false);
            installChair(true, false);
            installChair(false, true);
            System.out.println(
                "VEHICLE_PLACE_CANCEL_PASS scenarios=" + scenarios
                    + " checks="
                    + checks
                    + " nativeBlockUse=true vehicles=chair/broom joinCancel=true modes=survival/creative last=true"
                    + " names=blank/named model=true nbt=true blockCancel=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("VEHICLE_PLACE_CANCEL_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        world = server.worldServerForDimension(0);
        world.theChunkProviderServer.loadChunk(4, 4);
        world.setBlock(72, 90, 72, Blocks.stone);
        player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "VehiclePlaceCancel"),
            new ItemInWorldManager(world));
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        player.setPosition(70, 91, 72);
        player.inventory.currentItem = 0;
    }

    private void reset(boolean broom, boolean creative, boolean named) {
        if (joined != null) {
            // Native removal is deferred until the next tick; do not leave its old box in this same-tick fixture.
            joined.setPosition(0, -100, 0);
            world.removeEntity(joined);
        }
        joined = null;
        interactions = joins = 0;
        cancelJoin = cancelInteraction = false;
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        source = new ItemStack(broom ? ModItems.BROOM : ModItems.CHAIR);
        NBTTagCompound data = new NBTTagCompound();
        data.setString("UnrelatedVehicleData", "keep-me");
        source.setTagCompound(data);
        if (!broom) ItemChair.setData(source, new ItemChair.Data("touhou_little_maid:cushion", .375F, false, true));
        if (named) source.setStackDisplayName("Placed vehicle \u00a7b74");
        player.inventory.setInventorySlotContents(0, source);
    }

    private boolean use() {
        active = true;
        try {
            return player.theItemInWorldManager
                .activateBlockOrUseItem(player, world, source, 72, 90, 72, 1, .5F, 1, .5F);
        } finally {
            active = false;
        }
    }

    private void place(boolean broom, boolean creative, boolean named, boolean canceled) {
        reset(broom, creative, named);
        ItemStack original = source.copy();
        cancelJoin = canceled;
        require(use(), "join cancellation does not turn upstream vehicle item use into failure");
        require(
            interactions == 1 && joins == 1 && joined != null,
            "native block event and exactly one join are reached");
        require(joined.getClass() == (broom ? EntityBroom.class : EntityChair.class), "actual production vehicle type");
        require(
            world.loadedEntityList.contains(joined) == !canceled
                && (world.getEntityByID(joined.getEntityId()) == joined) == !canceled,
            "world indexes retain accepted vehicles and exclude canceled candidates");
        require(
            source.stackSize == (creative ? 1 : 0),
            "native use preserves creative stock and spends last survival item");
        require(
            ItemStack.areItemStackTagsEqual(original, source),
            "source name, model and unrelated NBT are conserved");
        require(
            (named ? original.getDisplayName() : "").equals(joined.getCustomName()),
            "candidate receives explicit name only");
        String owner = broom ? ((EntityBroom) joined).getOwner() : ((EntityChair) joined).getOwner();
        require(
            player.getUniqueID()
                .toString()
                .equals(owner),
            "candidate retains placing player's owner");
        if (!broom) {
            EntityChair chair = (EntityChair) joined;
            require(
                "touhou_little_maid:cushion".equals(chair.getModelId()) && chair.getMountedHeight() == .375F
                    && !chair.isTameableCanRide()
                    && chair.isNoGravity(),
                "candidate receives actual chair model and placement settings before join");
        }
        NBTTagCompound saved = new NBTTagCompound();
        joined.writeToNBT(saved);
        AbstractEntityFromItem loaded = broom ? new EntityBroom(world) : new EntityChair(world);
        loaded.readFromNBT(saved);
        require(
            joined.getCustomName()
                .equals(loaded.getCustomName()),
            "candidate name survives native entity NBT");
        if (!broom) {
            EntityChair chair = (EntityChair) loaded;
            require(
                chair.getMountedHeight() == .375F && !chair.isTameableCanRide() && chair.isNoGravity(),
                "chair model settings survive entity NBT");
        }
        ++scenarios;
        System.out.println(
            "VEHICLE_PLACE_CANCEL_CASE broom=" + broom
                + " creative="
                + creative
                + " named="
                + named
                + " canceled="
                + canceled
                + " PASS");
    }

    private void installChair(boolean creative, boolean canceled) {
        reset(false, creative, true);
        EntityBoat boat = new EntityBoat(world, 72, 92, 72);
        require(world.spawnEntityInWorld(boat), "spawn boat");
        cancelJoin = canceled;
        active = true;
        try {
            require(!player.interactWith(boat), "Forge consumes boat interaction");
            require(joins == 1 && player.ridingEntity == null, "one chair attempted, player stays outside");
            if (canceled) {
                require(boat.riddenByEntity == null && source.stackSize == 1, "canceled join preserves chair");
                return;
            }
            EntityChair chair = (EntityChair) joined;
            require(boat.riddenByEntity == chair && chair.ridingEntity == boat, "mounted chair");
            require(player.getHeldItem() == null && source.stackSize == 0, "both modes spend last chair");
            require(
                chair.getCustomName()
                    .equals(source.getDisplayName()) && chair.getMountedHeight() == .375F
                    && chair.getOwner()
                        .equals(
                            player.getUniqueID()
                                .toString())
                    && !chair.isTameableCanRide()
                    && chair.isNoGravity(),
                "chair settings and ownership");
            NBTTagCompound saved = new NBTTagCompound();
            require(chair.writeToNBTOptional(saved) && saved.hasKey("Riding"), "chair saves boat chain");
            player.inventory.setInventorySlotContents(0, new ItemStack(ModItems.CHAIR));
            player.interactWith(boat);
            require(
                joins == 1 && player.ridingEntity == chair
                    && boat.riddenByEntity == chair
                    && player.getHeldItem().stackSize == 1,
                "occupied boat preserves chair and held stack");
            player.mountEntity(null);
        } finally {
            active = false;
            world.removeEntity(boat);
        }
    }

    private void blockInteractionCanceled(boolean broom) {
        reset(broom, false, true);
        ItemStack original = source.copy();
        cancelInteraction = true;
        require(!use(), "outer Forge block interaction cancellation still rejects item use");
        require(interactions == 1 && joins == 0 && joined == null, "outer cancellation never attempts vehicle join");
        require(
            source.stackSize == 1 && ItemStack.areItemStackTagsEqual(original, source),
            "outer cancellation preserves complete source");
        ++scenarios;
        System.out.println("VEHICLE_PLACE_CANCEL_CASE blockCanceled broom=" + broom + " PASS");
    }

    private void require(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }

    private void finish(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), (result + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            failure.printStackTrace();
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
