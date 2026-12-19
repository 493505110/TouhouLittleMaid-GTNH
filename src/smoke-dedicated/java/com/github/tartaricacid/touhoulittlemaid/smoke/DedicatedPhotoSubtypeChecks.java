package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityPig;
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
import com.github.tartaricacid.touhoulittlemaid.item.ItemCamera;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native photo use with an independently registered maid subclass and observable transform/load order. */
public final class DedicatedPhotoSubtypeChecks {

    private static final int X = 704;
    private static final int Y = 100;
    private static final int Z = 620;
    private static final int STORED_VALUE = 37;
    private static final int EVENT_VALUE = 91;

    private final List<EntityMaid> joined = new ArrayList<>();
    private WorldServer world;
    private ItemStack activePhoto;
    private PhotoSubtypeMaid eventMaid;
    private PhotoSubtypeMaid joinedMaid;
    private UUID storedId;
    private boolean cancelJoin;
    private int transformEvents;
    private boolean cameraConversion;
    private int cameraExpectedReads;
    private PhotoSubtypeMaid cameraEventMaid;
    private int cameraEvents;

    public static int check(WorldServer world, EntityPlayerMP player) {
        DedicatedPhotoSubtypeChecks checks = new DedicatedPhotoSubtypeChecks();
        checks.world = world;
        int previousGameType = player.theItemInWorldManager.getGameType()
            .getID();
        int previousCurrentItem = player.inventory.currentItem;
        ItemStack previousSlotZero = player.inventory.getStackInSlot(0);
        double previousX = player.posX;
        double previousY = player.posY;
        double previousZ = player.posZ;
        boolean previousRejection = PhotoSubtypeMaid.rejectConstruction;
        MinecraftForge.EVENT_BUS.register(checks);
        try {
            PhotoSubtypeMaid.rejectConstruction = false;
            player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
            player.inventory.currentItem = 0;
            String subtypeId = EntityList.classToStringMapping.get(PhotoSubtypeMaid.class);
            require(
                subtypeId != null && subtypeId.equals("tlm_independent_backpack_addon.photo_subtype"),
                "independent addon registered its maid subclass");
            Entity constructed = EntityList.createEntityByName(subtypeId, world);
            require(constructed instanceof PhotoSubtypeMaid, "native entity registry constructs the actual subtype");
            require(!world.loadedEntityList.contains(constructed), "registry construction does not join the world");

            int count = checks.restore(player, X, false);
            count += checks.restore(player, X + 4, true);
            count += checks.rejectConstructor(player, X + 8);
            count += checks.rejectId(player, X + 12, "missing:photo_subtype");
            count += checks.rejectId(player, X + 16, EntityList.classToStringMapping.get(EntityPig.class));
            count += checks.rejectSubtypeFilm(player, X + 20);
            count += checks.backupCameraConversion(player);
            count += checks.captureCameraSubclass();
            System.out.println(
                "DEDICATED_PHOTO_SUBTYPE_PASS scenarios=8 registeredAddon=true actualSubclass=true eventBeforeLoad=true "
                    + "eventData=true uuid=true owner=true clickPosition=true canceledConsumed=true "
                    + "constructorFailureRetained=true invalidIdsRetained=true filmExactId=true filmBaseId=true "
                    + "cameraBaseId=true backupActualSubclass=true cameraActualSubclass=true");
            return count + 3;
        } finally {
            MinecraftForge.EVENT_BUS.unregister(checks);
            PhotoSubtypeMaid.rejectConstruction = previousRejection;
            for (EntityMaid maid : checks.joined) {
                world.removeEntity(maid);
                maid.setDead();
            }
            player.inventory.setInventorySlotContents(0, previousSlotZero);
            player.inventory.currentItem = previousCurrentItem;
            player.theItemInWorldManager.setGameType(WorldSettings.GameType.getByID(previousGameType));
            player.setPosition(previousX, previousY, previousZ);
        }
    }

    @SubscribeEvent
    public void cameraTransform(MaidAndItemTransformEvent.ToItem event) {
        if (!this.cameraConversion || event.getItem()
            .getItem() != ModItems.PHOTO) return;
        require(event.getMaid() instanceof PhotoSubtypeMaid, "camera conversion event observes the actual subclass");
        PhotoSubtypeMaid maid = (PhotoSubtypeMaid) event.getMaid();
        require(
            maid.getPhotoReadCount() == this.cameraExpectedReads && maid.getPhotoValue() == STORED_VALUE,
            "camera event sees subclass-specific state loaded only for backup conversion");
        require(!maid.isHomeMode(), "camera subclass event observes home disabled");
        require(
            event.getData()
                .getInteger(PhotoSubtypeMaid.VALUE_NBT) == STORED_VALUE,
            "camera conversion serializes subclass-specific data");
        require(
            event.getData()
                .getString("id")
                .equals(EntityList.classToStringMapping.get(EntityMaid.class)),
            "camera conversion event receives the upstream base maid ID");
        event.getData()
            .setBoolean("IndependentCameraEvent", true);
        this.cameraEventMaid = maid;
        this.cameraEvents++;
    }

    @SubscribeEvent
    public void transform(MaidAndItemTransformEvent.ToMaid event) {
        if (event.getItem() != this.activePhoto) return;
        require(event.getMaid() instanceof PhotoSubtypeMaid, "photo transform receives its actual registered subclass");
        this.eventMaid = (PhotoSubtypeMaid) event.getMaid();
        require(this.eventMaid.getPhotoReadCount() == 0, "photo transform precedes subclass NBT loading");
        require(this.eventMaid.getPhotoValue() == 0, "photo transform sees constructor subclass state");
        require(!this.storedId.equals(this.eventMaid.getUniqueID()), "photo transform precedes root UUID loading");
        require(!this.world.loadedEntityList.contains(this.eventMaid), "photo transform precedes world insertion");
        require(
            event.getData()
                .getInteger(PhotoSubtypeMaid.VALUE_NBT) == STORED_VALUE,
            "photo transform receives stored subclass data");
        event.getData()
            .setInteger(PhotoSubtypeMaid.VALUE_NBT, EVENT_VALUE);
        this.transformEvents++;
    }

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if (event.world != this.world || !(event.entity instanceof PhotoSubtypeMaid maid)
            || this.activePhoto == null
            || !maid.getUniqueID()
                .equals(this.storedId))
            return;
        require(this.joinedMaid == null, "photo attempts one subclass insertion");
        this.joinedMaid = maid;
        require(maid == this.eventMaid, "the transform candidate reaches native world insertion");
        require(
            maid.getPhotoReadCount() == 1 && maid.getPhotoValue() == EVENT_VALUE,
            "subclass loader applies event-amended data before insertion");
        if (this.cancelJoin) event.setCanceled(true);
    }

    private int restore(EntityPlayerMP player, int x, boolean canceled) {
        prepare(player, x);
        this.activePhoto = photo(player);
        this.cancelJoin = canceled;
        player.inventory.setInventorySlotContents(0, this.activePhoto);
        int previousEvents = this.transformEvents;
        require(use(player, x), "registered subclass photo use succeeds");
        require(this.transformEvents == previousEvents + 1, "photo posts one subclass transform event");
        require(
            this.joinedMaid != null && this.joinedMaid == this.eventMaid,
            "photo reaches real subclass entity-join event");
        require(this.storedId.equals(this.joinedMaid.getUniqueID()), "photo retains stored subclass UUID");
        require(
            player.getUniqueID()
                .toString()
                .equals(this.joinedMaid.func_152113_b()),
            "photo retains stored subclass owner UUID");
        require(
            this.joinedMaid.posX == x + 0.25D && this.joinedMaid.posY == Y && this.joinedMaid.posZ == Z + 0.75D,
            "photo uses native click coordinates");
        require(this.activePhoto.stackSize == 0, "photo is consumed after a valid subclass insertion attempt");
        require(
            this.world.loadedEntityList.contains(this.joinedMaid) != canceled,
            "native world membership follows the Forge join decision");
        require(
            (this.world.getEntityByID(this.joinedMaid.getEntityId()) == this.joinedMaid) != canceled,
            "native entity index follows the Forge join decision");
        if (!canceled) this.joined.add(this.joinedMaid);
        this.activePhoto = null;
        this.cancelJoin = false;
        return 9;
    }

    private int rejectConstructor(EntityPlayerMP player, int x) {
        prepare(player, x);
        this.activePhoto = photo(player);
        player.inventory.setInventorySlotContents(0, this.activePhoto);
        int previousEvents = this.transformEvents;
        PhotoSubtypeMaid.rejectConstruction = true;
        try {
            require(!use(player, x), "photo rejects a registered subtype whose constructor fails");
        } finally {
            PhotoSubtypeMaid.rejectConstruction = false;
        }
        require(this.activePhoto.stackSize == 1, "constructor failure retains the photo");
        require(player.getHeldItem() == this.activePhoto, "constructor failure preserves native held item");
        require(
            this.transformEvents == previousEvents && this.joinedMaid == null,
            "constructor failure precedes transform and join events");
        require(findMaid(this.storedId) == null, "constructor failure does not insert a fallback base maid");
        this.activePhoto = null;
        return 5;
    }

    private int rejectId(EntityPlayerMP player, int x, String id) {
        prepare(player, x);
        this.activePhoto = photo(player);
        this.activePhoto.getTagCompound()
            .getCompoundTag(AbstractStoreMaidItem.MAID_INFO)
            .setString("id", id);
        player.inventory.setInventorySlotContents(0, this.activePhoto);
        int previousEvents = this.transformEvents;
        require(!use(player, x), "photo rejects unknown or non-maid registered entity IDs");
        require(
            this.activePhoto.stackSize == 1 && player.getHeldItem() == this.activePhoto,
            "invalid entity ID preserves the photo");
        require(
            this.transformEvents == previousEvents && this.joinedMaid == null,
            "invalid entity ID produces no maid transform or join");
        require(findMaid(this.storedId) == null, "invalid entity ID does not insert a base maid");
        this.activePhoto = null;
        return 4;
    }

    private int rejectSubtypeFilm(EntityPlayerMP player, int x) {
        prepare(player, x);
        PhotoSubtypeMaid maid = new PhotoSubtypeMaid(this.world);
        maid.setMaidOwner(player);
        ItemStack film = ItemFilm.maidToFilm(maid);
        require(
            film.getTagCompound()
                .getCompoundTag(AbstractStoreMaidItem.MAID_INFO)
                .getString("id")
                .equals(EntityList.classToStringMapping.get(EntityMaid.class)),
            "subclass death film stores the upstream base maid ID");
        film.getTagCompound()
            .getCompoundTag(AbstractStoreMaidItem.MAID_INFO)
            .setString("id", EntityList.classToStringMapping.get(PhotoSubtypeMaid.class));
        require(
            !ItemFilm.filmToMaid(film, this.world, x, Y, Z, player),
            "film retains the upstream exact base-maid entity-ID requirement");
        require(film.stackSize == 1, "subclass entity ID does not consume a film");
        return 3;
    }

    private int backupCameraConversion(EntityPlayerMP player) {
        PhotoSubtypeMaid original = new PhotoSubtypeMaid(this.world);
        original.setMaidOwner(player);
        original.setPhotoValue(STORED_VALUE);
        NBTTagCompound backup = new NBTTagCompound();
        original.writeToNBT(backup);
        backup.setString("id", EntityList.classToStringMapping.get(PhotoSubtypeMaid.class));
        NBTTagCompound unchanged = (NBTTagCompound) backup.copy();
        this.cameraConversion = true;
        this.cameraExpectedReads = 1;
        this.cameraEventMaid = null;
        int previousEvents = this.cameraEvents;
        try {
            ItemStack photo = ItemCamera.createMaidPhoto(this.world, backup);
            require(
                photo != null && this.cameraEvents == previousEvents + 1 && this.cameraEventMaid != null,
                "backup conversion constructs and serializes its registered subclass");
            require(
                this.cameraEventMaid != original && original.getUniqueID()
                    .equals(this.cameraEventMaid.getUniqueID()),
                "backup conversion uses a new subclass instance loaded with the saved identity");
            NBTTagCompound data = AbstractStoreMaidItem.getMaidData(photo);
            require(
                data.getString("id")
                    .equals(EntityList.classToStringMapping.get(EntityMaid.class)),
                "backup camera photo uses the upstream base maid ID");
            require(
                data.getInteger(PhotoSubtypeMaid.VALUE_NBT) == STORED_VALUE
                    && data.getBoolean("IndependentCameraEvent"),
                "backup camera photo keeps subclass and event data");
            require(backup.equals(unchanged), "backup camera conversion leaves its source NBT unchanged");
            PhotoSubtypeMaid.rejectConstruction = true;
            require(
                ItemCamera.createMaidPhoto(this.world, backup) == null,
                "backup conversion rejects a failing registered subclass constructor");
            require(
                this.cameraEvents == previousEvents + 1,
                "failed backup constructor does not fire conversion event");
            return 7;
        } finally {
            PhotoSubtypeMaid.rejectConstruction = false;
            this.cameraConversion = false;
            this.cameraEventMaid = null;
        }
    }

    private int captureCameraSubclass() {
        final int x = 792;
        for (int chunkX = (x - 2) >> 4; chunkX <= (x + 4) >> 4; chunkX++) {
            this.world.theChunkProviderServer.loadChunk(chunkX, Z >> 4);
            require(
                this.world.getChunkProvider()
                    .chunkExists(chunkX, Z >> 4),
                "subclass capture chunk is loaded");
        }
        for (int dx = -2; dx <= 4; dx++) {
            this.world.setBlock(x + dx, Y - 1, Z, Blocks.stone, 0, 2);
            this.world.setBlockToAir(x + dx, Y, Z);
            this.world.setBlockToAir(x + dx, Y + 1, Z);
        }
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP owner = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "SubtypeCamera"),
            new ItemInWorldManager(this.world));
        owner.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        owner.inventory.currentItem = 0;
        owner.setPosition(x + 2.5D, Y, Z + 0.5D);
        owner.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        EmbeddedChannel channel = new EmbeddedChannel(owner.playerNetServerHandler.netManager);
        PhotoSubtypeMaid maid = new PhotoSubtypeMaid(this.world);
        maid.setPosition(x + 0.5D, Y, Z + 0.5D);
        maid.setMaidOwner(owner);
        maid.setPhotoValue(STORED_VALUE);
        maid.setNoAi(true);
        maid.setHomeMode(true);
        this.cameraConversion = true;
        this.cameraExpectedReads = 0;
        this.cameraEventMaid = null;
        this.activePhoto = null;
        int previousEvents = this.cameraEvents;
        try {
            require(this.world.spawnEntityInWorld(owner), "real subclass capture owner joins native lookup");
            require(
                this.world.spawnEntityInWorld(maid) && maid.isOwnedBy(owner),
                "actual subclass camera target joins its owner's world");
            ItemStack camera = new ItemStack(ModItems.CAMERA);
            owner.rotationYaw = 90.0F;
            owner.rotationPitch = 15.0F;
            owner.inventory.setInventorySlotContents(0, camera);
            require(owner.interactWith(maid), "real camera entity interaction accepts its owned subclass");
            require(
                this.cameraEvents == previousEvents + 1 && this.cameraEventMaid == maid,
                "live capture event receives the actual subclass target");
            EntityItem photo = null;
            for (Object entry : this.world.loadedEntityList) {
                if (!(entry instanceof EntityItem item) || item.isDead
                    || item.getEntityItem()
                        .getItem() != ModItems.PHOTO)
                    continue;
                NBTTagCompound data = AbstractStoreMaidItem.getMaidData(item.getEntityItem());
                if (data.getLong("UUIDMost") == maid.getUniqueID()
                    .getMostSignificantBits() && data.getLong("UUIDLeast")
                        == maid.getUniqueID()
                            .getLeastSignificantBits()) {
                    require(photo == null, "subclass capture produces one photo");
                    photo = item;
                }
            }
            require(photo != null && maid.isDead, "subclass camera capture inserts photo and removes the live target");
            NBTTagCompound data = AbstractStoreMaidItem.getMaidData(photo.getEntityItem());
            require(
                data.getString("id")
                    .equals(EntityList.classToStringMapping.get(EntityMaid.class)),
                "live subclass camera photo uses upstream base maid ID");
            require(
                data.getInteger(PhotoSubtypeMaid.VALUE_NBT) == STORED_VALUE
                    && data.getBoolean("IndependentCameraEvent"),
                "live camera photo keeps subclass-specific and event data");
            require(
                owner.getHeldItem() == camera && camera.getItemDamage() == 1,
                "subclass capture damages the original camera stack once");
            this.world.removeEntity(photo);
            photo.setDead();
            return 8;
        } finally {
            this.cameraConversion = false;
            this.cameraEventMaid = null;
            this.world.removeEntity(maid);
            maid.setDead();
            this.world.removeEntity(owner);
            owner.setDead();
            channel.finish();
        }
    }

    private ItemStack photo(EntityPlayerMP player) {
        PhotoSubtypeMaid maid = new PhotoSubtypeMaid(this.world);
        maid.setMaidOwner(player);
        maid.setPhotoValue(STORED_VALUE);
        ItemStack photo = new ItemStack(ModItems.PHOTO);
        AbstractStoreMaidItem.storeMaidData(photo, maid);
        NBTTagCompound data = AbstractStoreMaidItem.getMaidData(photo);
        require(
            data.getString("id")
                .equals(EntityList.classToStringMapping.get(PhotoSubtypeMaid.class)),
            "real stored subclass snapshot retains its registered entity ID");
        this.storedId = maid.getUniqueID();
        return photo;
    }

    private void prepare(EntityPlayerMP player, int x) {
        this.activePhoto = null;
        this.eventMaid = null;
        this.joinedMaid = null;
        this.cancelJoin = false;
        for (int chunkX = (x - 1) >> 4; chunkX <= (x + 3) >> 4; chunkX++) {
            this.world.theChunkProviderServer.loadChunk(chunkX, Z >> 4);
            require(
                this.world.getChunkProvider()
                    .chunkExists(chunkX, Z >> 4),
                "photo fixture chunk is loaded");
        }
        for (int dx = -1; dx <= 3; dx++) {
            this.world.setBlock(x + dx, Y - 1, Z, Blocks.stone, 0, 2);
            this.world.setBlockToAir(x + dx, Y, Z);
            this.world.setBlockToAir(x + dx, Y + 1, Z);
        }
        player.setPosition(x + 2.5D, Y, Z + 0.5D);
    }

    private boolean use(EntityPlayerMP player, int x) {
        return player.theItemInWorldManager
            .activateBlockOrUseItem(player, this.world, this.activePhoto, x, Y - 1, Z, 1, 0.25F, 1.0F, 0.75F);
    }

    private EntityMaid findMaid(UUID id) {
        for (Object entry : this.world.loadedEntityList) {
            if (entry instanceof EntityMaid maid && maid.getUniqueID()
                .equals(id)) return maid;
        }
        return null;
    }

    private static void require(boolean value, String message) {
        DedicatedAcceptanceSmoke.require(value, message);
    }
}
