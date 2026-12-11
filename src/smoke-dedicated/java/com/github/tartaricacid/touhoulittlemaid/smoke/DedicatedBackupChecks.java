package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAndItemTransformEvent;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ItemCamera;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.world.backups.MaidBackupsManager;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real server backup rotation, ownership and photo recovery survive a second JVM. */
public final class DedicatedBackupChecks {

    private static final UUID OWNER = UUID.fromString("12345678-1234-5678-1234-123456789abc");
    private static final UUID OTHER = UUID.fromString("87654321-1234-5678-1234-123456789abc");
    private static final UUID DAMAGED_OWNER = UUID.fromString("99999999-1234-5678-1234-123456789abc");
    private static final UUID AUTO = new UUID(0, 0x80000000L);
    private WorldServer world;
    private WorldServer nether;
    private ForgeChunkManager.Ticket ticket;
    private EntityMaid maid;
    private EntityMaid netherMaid;
    private EntityMaid distantMaid;
    private ItemStack distantPhoto;
    private CapturePlayer recoveryPlayer;
    private UUID distantId;
    private int tick;
    private int automaticSaves;
    private int itemEvents;
    private boolean cancelPhotoDrop;
    private boolean done;
    private boolean started;
    private boolean successful;
    private Throwable failure;
    private final Object mod;

    public DedicatedBackupChecks(Object mod) {
        this.mod = mod;
    }

    public void start() {
        this.started = true;
    }

    public boolean isDone() {
        return done;
    }

    public boolean successful() {
        return successful;
    }

    public Throwable failure() {
        return failure;
    }

    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this.mod,
            (tickets, loadedWorld) -> {
                for (ForgeChunkManager.Ticket old : tickets) ForgeChunkManager.releaseTicket(old);
            });
    }

    @SubscribeEvent
    public void toItem(MaidAndItemTransformEvent.ToItem event) {
        if (event.getItem()
            .getItem() == ModItems.PHOTO) {
            require(
                !event.getMaid()
                    .isHomeMode(),
                "photo event sees home disabled");
            event.getData()
                .getCompoundTag("ForgeData")
                .setString("BackupSmokeEvent", "converted");
            ++itemEvents;
        }
    }

    @SubscribeEvent
    public void toMaid(MaidAndItemTransformEvent.ToMaid event) {
        if (event.getItem()
            .getItem() == ModItems.PHOTO) {
            event.getData()
                .getCompoundTag("ForgeData")
                .setBoolean("BackupSmokePlaced", true);
        }
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (cancelPhotoDrop && event.entity instanceof EntityItem
            && ((EntityItem) event.entity).getEntityItem()
                .getItem() == ModItems.PHOTO) {
            event.setCanceled(true);
        }
    }

    private EntityMaid create(WorldServer target, UUID owner, String name, double x) {
        EntityMaid result = new EntityMaid(target);
        result.setPosition(x, 80, 32.5);
        result.setTamed(true);
        result.func_152115_b(owner.toString());
        result.setCustomNameTag(name);
        result.setSitting(true);
        result.setHomeMode(true);
        result.setSchedule(MaidSchedule.NIGHT);
        result.setSchedulePoint("work", 32, 80, 32);
        result.setSkinId("touhou_little_maid:hakurei_reimu");
        result.setSoundPackId("minecraft");
        result.setFavorability(100);
        result.setHealth(13);
        result.setPickupEnabled(false);
        result.setMaidBackpackId("big_backpack");
        result.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
        result.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.stick, 7));
        result.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, new ItemStack(Items.iron_helmet));
        ItemStack stored = new ItemStack(Items.diamond, 3);
        stored.setStackDisplayName("backup-storage");
        result.getMaidInventory()
            .setInventorySlotContents(6, stored);
        result.getEntityData()
            .setTag("BackupSmoke", new NBTTagCompound());
        require(result.setTask(TaskAttack.ID), "fixture task");
        return result;
    }

    private void prepare() throws Exception {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        nether = MinecraftServer.getServer()
            .worldServerForDimension(-1);
        require(nether != null && DimensionManager.getWorld(0) == world, "dimensions available");
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        ticket = ForgeChunkManager.requestTicket(this.mod, world, ForgeChunkManager.Type.NORMAL);
        require(ticket != null, "chunk ticket");
        for (int x = 1; x <= 3; x++) for (int z = 1; z <= 3; z++) {
            ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(x, z));
            world.theChunkProviderServer.loadChunk(x, z);
        }
        GeneralConfig.maidBackupMaxCount = 3;
        GeneralConfig.maidBackupIntervalSeconds = "write".equals(phase()) ? 5 : Integer.MAX_VALUE;
        if (!"write".equals(phase())) return;
        require(!Files.exists(Paths.get("backup-ids.txt")), "write phase needs a fresh directory");
        for (int x = 16; x <= 48; x++) for (int z = 16; z <= 48; z++) world.setBlock(x, 79, z, Blocks.stone);
        maid = create(world, OWNER, "backup-main", 32.5);
        netherMaid = create(nether, OWNER, "backup-nether", 32.5);
        MaidBackupsManager.save(netherMaid);
        world.theChunkProviderServer.loadChunk(64, 2);
        world.setBlock(1024, 79, 32, Blocks.stone);
        distantMaid = create(world, OWNER, "backup-unloaded", 1024.5);
        require(world.spawnEntityInWorld(distantMaid), "spawn distant indexed fixture");
        MaidBackupsManager.save(distantMaid);
        EntityMaid other = create(world, OTHER, "backup-other-owner", 38.5);
        MaidBackupsManager.save(other);
        EntityMaid automatic = create(world, OWNER, "backup-automatic-min-hash", 36.5);
        NBTTagCompound autoTag = new NBTTagCompound();
        automatic.writeToNBT(autoTag);
        autoTag.setLong("UUIDMost", AUTO.getMostSignificantBits());
        autoTag.setLong("UUIDLeast", AUTO.getLeastSignificantBits());
        automatic.readFromNBT(autoTag);
        require(
            automatic.getUniqueID()
                .hashCode() == Integer.MIN_VALUE,
            "negative hash boundary fixture");
        require(world.spawnEntityInWorld(automatic), "spawn automatic fixture");
        EntityMaid untamed = new EntityMaid(world);
        MaidBackupsManager.save(untamed);
        require(maid.getOwner() == null, "owner really offline during capture");
    }

    private void snapshot(int revision) {
        maid.setExperience(1000 + revision);
        maid.getEntityData()
            .getCompoundTag("BackupSmoke")
            .setInteger("Revision", revision);
        maid.getMaidInventory()
            .getStackInSlot(6)
            .getTagCompound()
            .setInteger("Revision", revision);
        MaidBackupsManager.save(maid);
        // Mutate both serializers' live source tags immediately after enqueueing the snapshot.
        maid.getEntityData()
            .getCompoundTag("BackupSmoke")
            .setInteger("Revision", -1);
        maid.getMaidInventory()
            .getStackInSlot(6)
            .getTagCompound()
            .setInteger("Revision", -1);
    }

    private void verifyWrite() throws Exception {
        MaidBackupsManager.awaitPendingWrites();
        UUID id = maid.getUniqueID();
        List<String> files = MaidBackupsManager.getMaidBackupFiles(world, OWNER, id);
        require(files.size() == 3, "four snapshots retain three: " + files);
        for (int i = 0; i < files.size(); i++) {
            NBTTagCompound data = MaidBackupsManager.readBackup(world, OWNER, id, files.get(i));
            require(data != null && data.getInteger("MaidExperience") == 1004 - i, "rotation order " + i);
            checkSnapshot(data, 4 - i);
        }
        require(
            MaidBackupsManager.getMaidIndex(world, OWNER)
                .containsKey(id),
            "offline owner index");
        require(
            MaidBackupsManager.getMaidIndex(world, OWNER)
                .containsKey(netherMaid.getUniqueID()),
            "cross-dimension index");
        require(
            MaidBackupsManager.getMaidIndex(world, OTHER)
                .size() == 1,
            "other owner isolated");
        require(
            MaidBackupsManager.getMaidBackupFiles(world, OTHER, id)
                .isEmpty(),
            "other owner cannot enumerate");
        require(MaidBackupsManager.readBackup(world, OTHER, id, files.get(0)) == null, "other owner cannot read");
        require(MaidBackupsManager.readBackup(world, OWNER, id, "../../index.dat") == null, "path traversal rejected");
        String netherFile = MaidBackupsManager.getMaidBackupFiles(nether, OWNER, netherMaid.getUniqueID())
            .get(0);
        require(
            MaidBackupsManager.readBackup(world, OWNER, netherMaid.getUniqueID(), netherFile) != null,
            "overworld reads nether backup");
        require(
            Files.isRegularFile(backupPath(OWNER, netherMaid.getUniqueID(), netherFile)),
            "nether file under overworld data");
        corruptInputs(id, files.get(0));
        corruptIndexRotation();
        String distantFile = MaidBackupsManager.getMaidBackupFiles(world, OWNER, distantMaid.getUniqueID())
            .get(0);
        Files.write(
            Paths.get("backup-ids.txt"),
            Arrays.asList(
                id.toString(),
                netherMaid.getUniqueID()
                    .toString(),
                files.get(0),
                netherFile,
                distantMaid.getUniqueID()
                    .toString(),
                distantFile),
            StandardCharsets.UTF_8);
        System.out.println("MAID_BACKUP_ROTATION_SCOPE_DETACH_PASS files=" + files);
    }

    private void corruptIndexRotation() throws Exception {
        EntityMaid fixture = create(world, DAMAGED_OWNER, "backup-damaged-index", 40.5);
        MaidBackupsManager.save(fixture);
        MaidBackupsManager.awaitPendingWrites();
        require(
            MaidBackupsManager.getMaidIndex(world, DAMAGED_OWNER)
                .containsKey(fixture.getUniqueID()),
            "damaged-index fixture starts valid");
        Path index = backupPath(DAMAGED_OWNER, fixture.getUniqueID(), "unused").getParent()
            .getParent()
            .resolve("index.dat");
        byte[] damaged = "intentionally damaged index".getBytes(StandardCharsets.UTF_8);
        Files.write(index, damaged);
        for (int revision = 1; revision <= 4; revision++) {
            fixture.setExperience(2000 + revision);
            MaidBackupsManager.save(fixture);
        }
        MaidBackupsManager.awaitPendingWrites();
        List<String> files = MaidBackupsManager.getMaidBackupFiles(world, DAMAGED_OWNER, fixture.getUniqueID());
        require(files.size() == 3, "damaged index still rotates snapshots: " + files);
        require(Arrays.equals(damaged, Files.readAllBytes(index)), "damaged index preserved unchanged");
        require(
            MaidBackupsManager.readBackup(world, DAMAGED_OWNER, fixture.getUniqueID(), files.get(0))
                .getInteger("MaidExperience") == 2004,
            "latest data survives damaged index");
        System.out.println("MAID_BACKUP_DAMAGED_INDEX_ROTATION_PASS");
    }

    private void corruptInputs(UUID id, String valid) throws Exception {
        String bad = "1900-01-01-00-00-00.dat";
        Path path = backupPath(OWNER, id, bad);
        Files.write(path, "broken nbt".getBytes(StandardCharsets.UTF_8));
        require(MaidBackupsManager.readBackup(world, OWNER, id, bad) == null, "corrupt file rejected");
        NBTTagCompound source = MaidBackupsManager.readBackup(world, OWNER, id, valid);
        NBTTagCompound changed = (NBTTagCompound) source.copy();
        changed.setString("OwnerUUID", OTHER.toString());
        writeCompressed(path, changed);
        require(MaidBackupsManager.readBackup(world, OWNER, id, bad) == null, "owner mismatch rejected");
        changed = (NBTTagCompound) source.copy();
        changed.setLong("UUIDMost", ~id.getMostSignificantBits());
        writeCompressed(path, changed);
        require(MaidBackupsManager.readBackup(world, OWNER, id, bad) == null, "UUID mismatch rejected");
        changed = (NBTTagCompound) source.copy();
        changed.setString("id", "Pig");
        writeCompressed(path, changed);
        require(MaidBackupsManager.readBackup(world, OWNER, id, bad) == null, "wrong entity type rejected");
        Files.delete(path);
    }

    private void checkSnapshot(NBTTagCompound data, int revision) {
        require(
            data != null && OWNER.toString()
                .equals(data.getString("OwnerUUID")),
            "owner NBT");
        require(
            data.getCompoundTag("ForgeData")
                .getCompoundTag("BackupSmoke")
                .getInteger("Revision") == revision,
            "detached ForgeData");
        EntityMaid restored = new EntityMaid(world);
        restored.readFromNBT((NBTTagCompound) data.copy());
        require(restored.isTamed() && restored.isSitting(), "tame and sitting state");
        require(
            restored.getExperience() == 1000 + revision && restored.getFavorability() == 100,
            "experience and favorability");
        require(Math.abs(restored.getHealth() - 13) < 0.001, "health state");
        require(
            restored.getSchedule() == MaidSchedule.NIGHT && restored.getTaskId()
                .equals(TaskAttack.ID),
            "schedule and task");
        require(
            restored.getSkinId()
                .equals("touhou_little_maid:hakurei_reimu")
                && restored.getSoundPackId()
                    .equals("minecraft"),
            "model and sound");
        require(
            restored.getMaidBackpackId()
                .equals("big_backpack"),
            "backpack");
        require(
            restored.getItemInHand(MaidInventory.MAIN_HAND)
                .getItem() == Items.iron_sword,
            "main hand");
        require(
            restored.getItemInHand(MaidInventory.OFF_HAND).stackSize == 7 && restored.getEquipmentInSlot(4)
                .getItem() == Items.iron_helmet,
            "off hand and armor");
        ItemStack storage = restored.getMaidInventory()
            .getStackInSlot(6);
        require(
            storage.stackSize == 3 && storage.getDisplayName()
                .equals("backup-storage")
                && storage.getTagCompound()
                    .getInteger("Revision") == revision,
            "detached item NBT");
    }

    private void read() throws Exception {
        List<String> ids = Files.readAllLines(Paths.get("backup-ids.txt"), StandardCharsets.UTF_8);
        require(ids.size() == 6, "saved manifest");
        UUID id = UUID.fromString(ids.get(0));
        UUID netherId = UUID.fromString(ids.get(1));
        require(
            MaidBackupsManager.getMaidIndex(nether, OWNER)
                .containsKey(id),
            "index reads after JVM restart from nether");
        require(
            MaidBackupsManager.getMaidBackupFiles(nether, OWNER, id)
                .size() == 3,
            "rotation survives JVM restart");
        NBTTagCompound data = MaidBackupsManager.readBackup(nether, OWNER, id, ids.get(2));
        checkSnapshot(data, 4);
        NBTTagCompound netherData = MaidBackupsManager.readBackup(nether, OWNER, netherId, ids.get(3));
        require(netherData.getInteger("Dimension") == -1, "nether snapshot survives restart");
        EntityMaid original = find(id);
        require(
            original != null && original.getClass() == EntityMaid.class,
            "original production entity loaded from Anvil");
        int before = itemEvents;
        ItemStack created = ItemCamera.createMaidPhoto(world, data);
        require(created != null && itemEvents == before + 1, "photo conversion event");
        NBTTagCompound photoData = AbstractStoreMaidItem.getMaidData(created);
        checkSnapshot(photoData, 4);
        require(
            !photoData.hasKey("Pos") && photoData.hasKey("Motion", 9) && !photoData.hasKey("Riding"),
            "photo overrides placement while preserving root motion");
        require((photoData.getByte("MaidFlags") & 1) == 0, "photo home disabled");
        require(
            photoData.getCompoundTag("ForgeData")
                .getString("BackupSmokeEvent")
                .equals("converted"),
            "photo event mutation retained");
        require(
            !data.getCompoundTag("ForgeData")
                .hasKey("BackupSmokeEvent"),
            "photo conversion leaves backup detached");
        CapturePlayer owner = new CapturePlayer(world, OWNER, "BackupOwner", true);
        owner.setPosition(40.5, 80, 32.5);
        fullInventoryDelivery(owner, data);
        ItemStack commandPhoto = commands(owner, id, ids.get(2));
        ItemStack originalPhoto = commandPhoto.copy();
        require(usePhoto(commandPhoto, owner, 42, 0.25F, 0.75F), "loaded duplicate UUID consumes photo attempt");
        require(commandPhoto.stackSize == 0, "duplicate photo attempt follows upstream consumption");
        original.setDead();
        commandPhoto = originalPhoto.copy();
        world.setBlock(42, 80, 32, Blocks.stone);
        require(!usePhoto(commandPhoto, owner, 42, 0.25F, 0.75F), "occupied click target rejects photo recovery");
        require(
            ItemStack.areItemStacksEqual(commandPhoto, originalPhoto),
            "collision denial preserves photo NBT and count");
        world.setBlockToAir(42, 80, 32);
        commandPhoto = originalPhoto.copy();
        require(usePhoto(commandPhoto, owner, 42, 0.25F, 0.75F), "real photo placement succeeds after removal");
        require(commandPhoto.stackSize == 0, "photo consumed only after successful placement");
        EntityMaid placed = find(id);
        require(
            placed != null && placed.dimension == 0
                && placed.posX == 42.25
                && placed.posY == 80
                && placed.posZ == 32.75,
            "restored UUID position, click point and dimension");
        require(
            !placed.isHomeMode() && placed.getEntityData()
                .getBoolean("BackupSmokePlaced"),
            "home disabled and restore event");
        NBTTagCompound placedData = new NBTTagCompound();
        placed.writeToNBT(placedData);
        checkSnapshot(placedData, 4);
        ItemStack netherPhoto = ItemCamera.createMaidPhoto(world, netherData);
        require(netherPhoto != null, "cross-dimension recovery photo");
        require(usePhoto(netherPhoto, owner, 46, 0.5F, 0.5F), "nether snapshot places in overworld");
        EntityMaid fromNether = find(netherId);
        require(netherPhoto.stackSize == 0 && fromNether != null, "cross-dimension photo consumed after spawn");
        require(
            fromNether.dimension == 0 && fromNether.posX == 46.5 && fromNether.posY == 80 && fromNether.posZ == 32.5,
            "cross-dimension UUID position and actual dimension");
        require(
            OWNER.toString()
                .equals(fromNether.func_152113_b()) && fromNether.isTamed(),
            "cross-dimension owner preserved");
        require(
            fromNether.getItemInHand(MaidInventory.MAIN_HAND)
                .getItem() == Items.iron_sword && fromNether.getItemInHand(MaidInventory.OFF_HAND).stackSize == 7,
            "cross-dimension hands preserved");
        ItemStack netherStorage = fromNether.getMaidInventory()
            .getStackInSlot(6);
        require(
            netherStorage.stackSize == 3 && netherStorage.getDisplayName()
                .equals("backup-storage"),
            "cross-dimension inventory NBT preserved");
        require(!fromNether.isHomeMode(), "cross-dimension recovery home disabled");
        System.out.println("DEDICATED_PHOTO_CLICK_LOCATION_PASS nativeItemUse=true offset=0.25/0.75 center=true");
        System.out.println("MAID_BACKUP_CROSS_DIMENSION_PHOTO_PLACE_PASS");
        distantId = UUID.fromString(ids.get(4));
        distantPhoto = ItemCamera
            .createMaidPhoto(world, MaidBackupsManager.readBackup(world, OWNER, distantId, ids.get(5)));
        require(distantPhoto != null, "distant photo");
        world.theChunkProviderServer.loadChunk(64, 2);
        require(find(distantId) != null, "distant fixture really loaded from Anvil");
        world.theChunkProviderServer.unloadChunksIfNotNearSpawn(64, 2);
        world.theChunkProviderServer.unloadQueuedChunks();
        require(!world.theChunkProviderServer.chunkExists(64, 2), "distant chunk really unloaded");
        recoveryPlayer = owner;
        System.out.println("MAID_BACKUP_RESTART_PHOTO_COMMAND_PLACE_PASS events=" + itemEvents);
    }

    private void unloadedRecovery() {
        require(find(distantId) == null, "unloaded original absent from loaded entities");
        ItemStack retryPhoto = distantPhoto.copy();
        boolean previousLoading = world.theChunkProviderServer.loadChunkOnProvideRequest;
        boolean placed;
        world.theChunkProviderServer.loadChunkOnProvideRequest = false;
        try {
            placed = ModItems.PHOTO.onItemUse(distantPhoto, recoveryPlayer, world, 44, 79, 32, 1, 0.5F, 1, 0.5F);
        } finally {
            world.theChunkProviderServer.loadChunkOnProvideRequest = previousLoading;
        }
        require(placed, "unloaded indexed duplicate photo attempt is handled");
        require(distantPhoto.stackSize == 0, "unloaded duplicate photo attempt follows upstream consumption");
        EntityMaid original = find(distantId);
        require(
            original != null && world.theChunkProviderServer.chunkExists(64, 2),
            "duplicate check loads original indexed chunk");
        original.setDead();
        // Reinsert a stale last-known entry to prove an absent original does not block genuine recovery.
        EntityMaid stale = create(world, OWNER, "stale-index", 1024.5);
        NBTTagCompound staleData = new NBTTagCompound();
        stale.writeToNBT(staleData);
        staleData.setLong("UUIDMost", distantId.getMostSignificantBits());
        staleData.setLong("UUIDLeast", distantId.getLeastSignificantBits());
        stale.readFromNBT(staleData);
        MaidWorldData.get(world)
            .track(stale);
        distantPhoto = retryPhoto;
        require(
            ModItems.PHOTO.onItemUse(distantPhoto, recoveryPlayer, world, 44, 79, 32, 1, 0.5F, 1, 0.5F),
            "stale index permits recovery after actual removal");
        require(
            distantPhoto.stackSize == 0 && find(distantId) != null,
            "distant photo consumed after successful recovery");
        System.out.println("MAID_BACKUP_UNLOADED_DUPLICATE_STALE_INDEX_PASS");
    }

    private boolean usePhoto(ItemStack photo, CapturePlayer owner, int x, float hitX, float hitZ) {
        owner.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        owner.inventory.currentItem = 0;
        owner.inventory.setInventorySlotContents(0, photo);
        return owner.theItemInWorldManager.activateBlockOrUseItem(owner, world, photo, x, 79, 32, 1, hitX, 1.0F, hitZ);
    }

    private void fullInventoryDelivery(CapturePlayer player, NBTTagCompound data) {
        for (int i = 0; i < player.inventory.mainInventory.length; i++)
            player.inventory.setInventorySlotContents(i, new ItemStack(Blocks.dirt, 64));
        cancelPhotoDrop = true;
        require(!ItemCamera.giveMaidPhoto(world, data, player), "canceled full-inventory drop reports failure");
        cancelPhotoDrop = false;
        require(ItemCamera.giveMaidPhoto(world, data, player), "full inventory drops successful photo");
        CapturePlayer wrong = new CapturePlayer(world, OTHER, "WrongOwner", true);
        require(!ItemCamera.giveMaidPhoto(world, data, wrong), "photo delivery rejects wrong owner");
        for (int i = 0; i < player.inventory.mainInventory.length; i++)
            player.inventory.setInventorySlotContents(i, null);
    }

    private ItemStack commands(CapturePlayer owner, UUID id, String file) {
        MinecraftServer server = MinecraftServer.getServer();
        CapturePlayer denied = new CapturePlayer(world, OTHER, "DeniedOwner", false);
        require(
            server.getCommandManager()
                .executeCommand(denied, "tlm backup get BackupOwner") == 0,
            "command permission denied");
        require(!denied.messages.isEmpty(), "permission denial feedback");
        server.getConfigurationManager().playerEntityList.add(owner);
        try {
            CapturePlayer admin = new CapturePlayer(world, OTHER, "BackupAdmin", true);
            require(
                server.getCommandManager()
                    .executeCommand(admin, "tlm backup get BackupOwner") == 1,
                "administrator can query another online player's backup list");
            boolean targetReceived = false;
            for (IChatComponent message : owner.messages) {
                if (message.getChatStyle()
                    .getChatClickEvent() != null) targetReceived = true;
            }
            require(targetReceived, "backup query list and clickable links are sent to the target player");
            require(admin.messages.isEmpty(), "querying operator does not receive the target player's list");
            System.out.println("DEDICATED_BACKUP_QUERY_RECIPIENT_PASS targetPlayer=true commandSender=false");
            owner.messages.clear();
            require(
                server.getCommandManager()
                    .executeCommand(owner, "tlm backup get BackupOwner") == 1,
                "registered command lists maids");
            boolean clickable = false;
            for (IChatComponent message : owner.messages) if (message.getChatStyle()
                .getChatClickEvent() != null) clickable = true;
            require(clickable, "index chat provides clickable drilldown");
            require(
                server.getCommandManager()
                    .executeCommand(owner, "tlm backup get BackupOwner " + id) == 1,
                "registered command lists snapshots");
            require(
                server.getCommandManager()
                    .executeCommand(owner, "tlm backup get BackupOwner " + id + " " + file) == 1,
                "registered command restores photo");
        } finally {
            server.getConfigurationManager().playerEntityList.remove(owner);
        }
        ItemStack result = null;
        for (ItemStack stack : owner.inventory.mainInventory) if (stack != null && stack.getItem() == ModItems.PHOTO) {
            require(result == null, "exactly one command photo");
            result = stack;
        }
        require(result != null, "command delivered photo");
        return result;
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (!started || done || event.phase != TickEvent.Phase.END) return;
        try {
            ++tick;
            if (tick == 20) prepare();
            if ("write".equals(phase())) {
                if (tick >= 21 && tick <= 24) snapshot(tick - 20);
                if (tick == 35) verifyWrite();
                if (tick > 20 && world != null
                    && world.getTotalWorldTime() % 100 == Math.floorMod((long) AUTO.hashCode(), 100L)) {
                    MaidBackupsManager.awaitPendingWrites();
                    require(
                        !MaidBackupsManager.getMaidBackupFiles(world, OWNER, AUTO)
                            .isEmpty(),
                        "automatic save on UUID/world-time offset");
                    ++automaticSaves;
                }
                if (tick == 140) {
                    require(automaticSaves > 0, "automatic negative-hash scheduled backup observed");
                    maid.readFromNBT(
                        MaidBackupsManager.readBackup(
                            world,
                            OWNER,
                            maid.getUniqueID(),
                            Files.readAllLines(Paths.get("backup-ids.txt"), StandardCharsets.UTF_8)
                                .get(2)));
                    require(world.spawnEntityInWorld(maid), "persist original for duplicate recovery test");
                    System.out.println("MAID_BACKUP_AUTOMATIC_MIN_HASH_PASS count=" + automaticSaves);
                    finish();
                }
            } else if ("read".equals(phase()) && tick == 40) {
                read();
            } else if ("read".equals(phase()) && tick == 41) {
                unloadedRecovery();
                finish();
            } else if (tick == 160) {
                throw new AssertionError("explicit write/read phase required");
            }
        } catch (Throwable failure) {
            this.failure = failure;
            System.out.println("MAID_BACKUP_FAIL phase=" + phase() + " tick=" + tick);
            failure.printStackTrace();
            stop();
        }
    }

    private void finish() throws Exception {
        MaidBackupsManager.awaitPendingWrites();
        world.saveAllChunks(true, null);
        successful = true;
        System.out.println("MAID_BACKUP_COMPLETE_PASS phase=" + phase());
        stop();
    }

    private void stop() {
        done = true;
        if (ticket != null) ForgeChunkManager.releaseTicket(ticket);
        // Orchestrator advances to the actual third-party entity and save checks.
    }

    private EntityMaid find(UUID id) {
        for (Object object : world.loadedEntityList) {
            Entity entity = (Entity) object;
            if (entity instanceof EntityMaid && !entity.isDead
                && entity.getUniqueID()
                    .equals(id))
                return (EntityMaid) entity;
        }
        return null;
    }

    private Path backupPath(UUID owner, UUID id, String file) {
        return world.getSaveHandler()
            .getWorldDirectory()
            .toPath()
            .resolve("data/maid_backups")
            .resolve(owner.toString())
            .resolve(id.toString())
            .resolve(file);
    }

    private static void writeCompressed(Path path, NBTTagCompound data) throws Exception {
        try (FileOutputStream stream = new FileOutputStream(path.toFile())) {
            CompressedStreamTools.writeCompressed(data, stream);
        }
    }

    private static String phase() {
        return System.getProperty("tlm.backup.phase", "");
    }

    private static void require(boolean value, String note) {
        if (!value) throw new AssertionError(note);
    }

    private static final class CapturePlayer extends FakePlayer {

        private final boolean permitted;
        private final List<IChatComponent> messages = new ArrayList<>();

        private CapturePlayer(WorldServer world, UUID id, String name, boolean permitted) {
            super(world, new GameProfile(id, name));
            this.permitted = permitted;
        }

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return permitted;
        }

        @Override
        public void addChatMessage(IChatComponent message) {
            messages.add(message);
        }
    }
}
