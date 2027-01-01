package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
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

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAndItemTransformEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Real server camera interaction, canceled photo joins and restoration of complete or partial home areas. */
public final class DedicatedCameraCaptureChecks {

    private static final int X = 752;
    private static final int Y = 100;
    private static final int Z = 620;
    private static final String[] POINT_TYPES = { "work", "idle", "rest" };

    private final List<EntityItem> photos = new ArrayList<>();
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private WorldServer world;
    private EntityMaid activeMaid;
    private EntityItem observedPhoto;
    private boolean cancelPhoto;
    private boolean mutateLiveSchedule;
    private int transformEvents;

    private DedicatedCameraCaptureChecks() {}

    public static int check(WorldServer world) {
        DedicatedCameraCaptureChecks checks = new DedicatedCameraCaptureChecks();
        checks.world = world;
        MinecraftForge.EVENT_BUS.register(checks);
        try {
            int count = checks.capture(X, true);
            count += checks.capture(X + 16, false);
            count += checks.ordinaryCameraItem();
            System.out.println(
                "DEDICATED_CAMERA_CAPTURE_PASS cases=2 nativePlayerInteraction=true originalCameraStack=true "
                    + "toItemHomeDisabled=true canceledDrop=true completeHome=true missingIdleRest=true "
                    + "callbackMutationRollback=true immediateRetry=true cameraOrdinaryItem=true actualSocket=false");
            return count;
        } finally {
            MinecraftForge.EVENT_BUS.unregister(checks);
            for (EntityItem photo : checks.photos) {
                world.removeEntity(photo);
                photo.setDead();
            }
            for (EmbeddedChannel channel : checks.channels) channel.finish();
        }
    }

    @SubscribeEvent
    public void transforming(MaidAndItemTransformEvent.ToItem event) {
        if (event.getMaid() != this.activeMaid || event.getItem()
            .getItem() != ModItems.PHOTO) return;
        require(!this.activeMaid.isHomeMode(), "camera transform event observes the live maid with home disabled");
        require(
            (event.getData()
                .getByte("MaidFlags") & 1) == 0,
            "camera snapshot has home disabled before the event");
        event.getData()
            .setBoolean("CameraCaptureEvent", true);
        this.transformEvents++;
        if (this.mutateLiveSchedule) {
            this.activeMaid.clearSchedulePoints();
            for (int i = 0; i < POINT_TYPES.length; i++) {
                this.activeMaid.setSchedulePoint(POINT_TYPES[i], X + 100 + i, Y + 10, Z + 50);
            }
            this.activeMaid.setScheduleDimension(this.world.provider.dimensionId + 100);
            this.activeMaid.setScheduleConfigured(false);
        }
    }

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if (event.world != this.world || this.activeMaid == null
            || !(event.entity instanceof EntityItem item)
            || item.getEntityItem()
                .getItem() != ModItems.PHOTO)
            return;
        NBTTagCompound data = AbstractStoreMaidItem.getMaidData(item.getEntityItem());
        UUID id = new UUID(data.getLong("UUIDMost"), data.getLong("UUIDLeast"));
        if (!id.equals(this.activeMaid.getUniqueID())) return;
        require(this.observedPhoto == null, "camera produces one native photo join per attempt");
        this.observedPhoto = item;
        if (this.cancelPhoto) event.setCanceled(true);
        else this.photos.add(item);
    }

    private int capture(int x, boolean allPoints) {
        prepareFloor(x);
        EntityPlayerMP owner = player(x);
        EntityMaid maid = new EntityMaid(this.world);
        maid.setPosition(x + 0.5D, Y, Z + 0.5D);
        maid.setMaidOwner(owner);
        maid.setNoAi(true);
        maid.clearSchedulePoints();
        maid.setSchedulePoint("work", x - 4, Y, Z - 2);
        if (allPoints) {
            maid.setSchedulePoint("idle", x + 3, Y, Z + 4);
            maid.setSchedulePoint("rest", x + 5, Y, Z - 3);
        }
        maid.setScheduleDimension(this.world.provider.dimensionId);
        maid.setScheduleConfigured(true);
        maid.setHomeMode(true);
        require(maid.isHomeMode() && maid.isOwnedBy(owner), "native world resolves the camera fixture owner");
        require(this.world.spawnEntityInWorld(maid), "camera target joins the native world");
        int[][] originalPoints = snapshotPoints(maid);
        int originalDimension = maid.getScheduleDimension();
        boolean originalConfigured = maid.isScheduleConfigured();
        ItemStack camera = new ItemStack(ModItems.CAMERA);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("CameraFixture", allPoints ? "complete" : "partial");
        camera.setTagCompound(tag);
        ItemStack originalCamera = camera.copy();
        owner.rotationYaw = 90.0F;
        owner.rotationPitch = 15.0F;
        owner.inventory.setInventorySlotContents(0, camera);
        this.activeMaid = maid;
        this.cancelPhoto = true;
        this.mutateLiveSchedule = true;
        this.observedPhoto = null;
        int previousEvents = this.transformEvents;
        try {
            require(owner.interactWith(maid), "real player interaction routes to the production camera item");
            require(
                this.transformEvents == previousEvents + 1 && this.observedPhoto != null,
                "camera cancellation follows one transform and a real photo entity-join event");
            EntityItem rejectedPhoto = this.observedPhoto;
            require(
                !this.world.loadedEntityList.contains(rejectedPhoto)
                    && this.world.getEntityByID(rejectedPhoto.getEntityId()) != rejectedPhoto,
                "canceled camera photo is absent from native entity indexes");
            require(
                maid.isEntityAlive() && this.world.loadedEntityList.contains(maid),
                "canceled photo drop retains the live maid");
            require(
                maid.isHomeMode() && maid.isScheduleConfigured() == originalConfigured
                    && maid.getScheduleDimension() == originalDimension,
                "canceled camera capture restores home mode and schedule metadata");
            require(
                Arrays.deepEquals(originalPoints, snapshotPoints(maid)),
                "canceled camera capture restores all original home points including missing points");
            require(
                owner.getHeldItem() == camera && ItemStack.areItemStacksEqual(camera, originalCamera),
                "canceled camera capture preserves the original held camera stack and NBT");
            require(
                AbstractStoreMaidItem.getMaidData(rejectedPhoto.getEntityItem())
                    .getBoolean("CameraCaptureEvent"),
                "photo join receives event-amended snapshot data");

            this.cancelPhoto = false;
            this.mutateLiveSchedule = false;
            this.observedPhoto = null;
            require(owner.interactWith(maid), "the same camera can retry immediately after canceled photo insertion");
            require(
                this.transformEvents == previousEvents + 2 && this.observedPhoto != null,
                "successful retry runs the production transform and photo insertion");
            EntityItem photo = this.observedPhoto;
            require(
                this.world.loadedEntityList.contains(photo) && this.world.getEntityByID(photo.getEntityId()) == photo,
                "successful retry inserts the photo into native indexes");
            require(maid.isDead && !maid.isHomeMode(), "successful retry captures the maid with home disabled");
            require(
                owner.getHeldItem() == camera && camera.getItemDamage() == 1 && camera.stackSize == 1,
                "successful retry damages the original held camera once");
            require(
                originalCamera.getTagCompound()
                    .getString("CameraFixture")
                    .equals(
                        camera.getTagCompound()
                            .getString("CameraFixture")),
                "successful retry preserves camera NBT");
            NBTTagCompound snapshot = AbstractStoreMaidItem.getMaidData(photo.getEntityItem());
            require(
                (snapshot.getByte("MaidFlags") & 1) == 0 && snapshot.getBoolean("CameraCaptureEvent"),
                "successful camera snapshot keeps home disabled and transform event data");
            return 14;
        } finally {
            this.activeMaid = null;
            this.observedPhoto = null;
            this.cancelPhoto = false;
            this.mutateLiveSchedule = false;
            this.world.removeEntity(maid);
            maid.setDead();
            this.world.removeEntity(owner);
            owner.setDead();
        }
    }

    private int ordinaryCameraItem() {
        EntityItem dropped = new EntityItem(this.world, X + 0.5D, -1.0D, Z + 0.5D, new ItemStack(ModItems.CAMERA));
        dropped.motionX = 0.0D;
        dropped.motionY = 0.0D;
        dropped.motionZ = 0.0D;
        dropped.onUpdate();
        require(!dropped.isEntityInvulnerable(), "dropped camera retains ordinary item vulnerability");
        require(
            dropped.posY < -1.0D && dropped.motionY < 0.0D,
            "dropped camera retains ordinary item gravity below zero");
        return 2;
    }

    private void prepareFloor(int x) {
        for (int chunkX = (x - 8) >> 4; chunkX <= (x + 8) >> 4; chunkX++) {
            this.world.theChunkProviderServer.loadChunk(chunkX, Z >> 4);
            require(
                this.world.getChunkProvider()
                    .chunkExists(chunkX, Z >> 4),
                "camera fixture chunk is loaded");
        }
        for (int dx = -8; dx <= 8; dx++) {
            this.world.setBlock(x + dx, Y - 1, Z, Blocks.stone, 0, 2);
            this.world.setBlockToAir(x + dx, Y, Z);
            this.world.setBlockToAir(x + dx, Y + 1, Z);
        }
    }

    private EntityPlayerMP player(int x) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "CameraCapture"),
            new ItemInWorldManager(this.world));
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        player.inventory.currentItem = 0;
        player.setPosition(x + 2.5D, Y, Z + 0.5D);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        // FML addons inspect the actual connection during player join; keep the same local-channel
        // boundary as the existing release GUI checks rather than leaving NetworkManager.channel null.
        this.channels.add(new EmbeddedChannel(player.playerNetServerHandler.netManager));
        require(this.world.spawnEntityInWorld(player), "real camera owner joins the native world for ownership lookup");
        return player;
    }

    private static int[][] snapshotPoints(EntityMaid maid) {
        int[][] points = new int[POINT_TYPES.length][];
        for (int i = 0; i < POINT_TYPES.length; i++) {
            int[] point = maid.getSchedulePoint(POINT_TYPES[i]);
            points[i] = point == null ? null : point.clone();
        }
        return points;
    }

    private static void require(boolean value, String message) {
        DedicatedAcceptanceSmoke.require(value, message);
    }
}
