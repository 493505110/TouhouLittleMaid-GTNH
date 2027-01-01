package com.github.tartaricacid.touhoulittlemaid.world.backups;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream world/backups/MaidBackupsManager — 1.7.10 compressed NBT and overworld save directory.
public final class MaidBackupsManager {

    private static final String BACKUP_DIRECTORY = "maid_backups";
    private static final String INDEX_FILE = "index.dat";
    private static final Pattern BACKUP_FILE_NAME = Pattern
        .compile("\\d{4}-\\d{2}-\\d{2}-\\d{2}-\\d{2}-\\d{2}(?:-\\d{3})?\\.dat");
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss-SSS");
    private static final AtomicLong LAST_CAPTURE_TIME = new AtomicLong();
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "TLM-Maid-Backups");
        thread.setDaemon(true);
        return thread;
    });

    private MaidBackupsManager() {}

    /** Captures mutable entity state on the world thread, then writes the copy asynchronously. */
    public static void save(EntityMaid maid) {
        if (maid == null || maid.worldObj == null || maid.worldObj.isRemote || !maid.isEntityAlive()) {
            return;
        }
        UUID ownerId = parseUuid(maid.func_152113_b());
        Path root = backupRoot(maid.worldObj);
        if (ownerId == null || root == null) {
            return;
        }
        try {
            NBTTagCompound entityData = new NBTTagCompound();
            if (!maid.writeMountToNBT(entityData)) {
                return;
            }
            NBTTagCompound indexData = new NBTTagCompound();
            indexData.setString("Name", maid.getCommandSenderName());
            indexData.setInteger("Dimension", maid.dimension);
            indexData.setDouble("X", maid.posX);
            indexData.setDouble("Y", maid.posY);
            indexData.setDouble("Z", maid.posZ);
            long timestamp = LAST_CAPTURE_TIME
                .updateAndGet(previous -> Math.max(System.currentTimeMillis(), previous + 1));
            indexData.setLong("Timestamp", timestamp);
            Path ownerDirectory = root.resolve(ownerId.toString());
            UUID maidId = maid.getUniqueID();
            String fileName = FILE_TIME.format(
                Instant.ofEpochMilli(timestamp)
                    .atZone(ZoneId.systemDefault()))
                + ".dat";
            // ForgeData and extension serializers may retain live tags: detach the entire snapshot before queuing it.
            NBTTagCompound snapshot = (NBTTagCompound) entityData.copy();
            int retainedCount = GeneralConfig.maidBackupMaxCount;
            WRITER.execute(() -> writeBackup(ownerDirectory, fileName, maidId, snapshot, indexData, retainedCount));
        } catch (RuntimeException e) {
            TouhouLittleMaid.LOGGER.error("Failed to capture maid backup for {}", maid.getUniqueID(), e);
        }
    }

    public static Map<UUID, IndexEntry> getMaidIndex(World world, UUID ownerId) {
        Path root = backupRoot(world);
        if (root == null) {
            return Map.of();
        }
        NBTTagCompound index = readCompressed(
            root.resolve(ownerId.toString())
                .resolve(INDEX_FILE)
                .toFile());
        if (index == null) {
            return Map.of();
        }
        Map<UUID, IndexEntry> entries = new LinkedHashMap<>();
        for (String key : index.func_150296_c()) {
            UUID maidId = parseUuid(key);
            if (maidId == null || !index.hasKey(key, 10)) {
                continue;
            }
            NBTTagCompound data = index.getCompoundTag(key);
            entries.put(
                maidId,
                new IndexEntry(
                    data.getString("Name"),
                    data.getInteger("Dimension"),
                    data.getDouble("X"),
                    data.getDouble("Y"),
                    data.getDouble("Z"),
                    data.getLong("Timestamp")));
        }
        return entries;
    }

    public static List<String> getMaidBackupFiles(World world, UUID ownerId, UUID maidId) {
        Path root = backupRoot(world);
        if (root == null) {
            return List.of();
        }
        File directory = root.resolve(ownerId.toString())
            .resolve(maidId.toString())
            .toFile();
        File[] files = directory.listFiles(
            (parent, name) -> BACKUP_FILE_NAME.matcher(name)
                .matches());
        if (files == null) {
            return List.of();
        }
        Arrays.sort(
            files,
            Comparator.comparing(File::getName)
                .reversed());
        List<String> names = new ArrayList<>(files.length);
        for (File file : files) {
            if (file.isFile()) {
                names.add(file.getName());
            }
        }
        return names;
    }

    public static NBTTagCompound readBackup(World world, UUID ownerId, UUID maidId, String fileName) {
        if (fileName == null || !BACKUP_FILE_NAME.matcher(fileName)
            .matches()) {
            return null;
        }
        Path root = backupRoot(world);
        if (root == null) {
            return null;
        }
        File file = root.resolve(ownerId.toString())
            .resolve(maidId.toString())
            .resolve(fileName)
            .toFile();
        NBTTagCompound data = readCompressed(file);
        if (data == null || !data.hasKey("UUIDMost", 4)
            || !data.hasKey("UUIDLeast", 4)
            || !new UUID(data.getLong("UUIDMost"), data.getLong("UUIDLeast")).equals(maidId)
            || !ownerId.equals(parseUuid(data.getString("OwnerUUID")))) {
            return null;
        }
        Class<? extends Entity> entityType = EntityList.stringToClassMapping.get(data.getString("id"));
        return entityType != null && EntityMaid.class.isAssignableFrom(entityType) ? data : null;
    }

    /** Drains queued snapshots on normal server shutdown; the executor remains reusable for integrated worlds. */
    public static void awaitPendingWrites() {
        try {
            WRITER.submit(() -> {})
                .get(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
            TouhouLittleMaid.LOGGER.warn("Interrupted while waiting for maid backups to finish");
        } catch (ExecutionException | TimeoutException e) {
            TouhouLittleMaid.LOGGER.warn("Could not finish pending maid backups", e);
        }
    }

    private static void writeBackup(Path ownerDirectory, String fileName, UUID maidId, NBTTagCompound entityData,
        NBTTagCompound indexData, int retainedCount) {
        Path maidDirectory = ownerDirectory.resolve(maidId.toString());
        try {
            Files.createDirectories(maidDirectory);
            writeCompressedAtomically(entityData, maidDirectory.resolve(fileName));
            pruneOldBackups(maidDirectory, Math.max(1, retainedCount));
            File indexFile = ownerDirectory.resolve(INDEX_FILE)
                .toFile();
            NBTTagCompound allEntries = readCompressed(indexFile);
            if (allEntries == null) {
                if (indexFile.exists()) {
                    // Preserve a damaged index for manual recovery instead of silently losing every other entry.
                    throw new IOException("Cannot update unreadable maid backup index: " + indexFile);
                }
                allEntries = new NBTTagCompound();
            }
            allEntries.setTag(maidId.toString(), indexData);
            writeCompressedAtomically(allEntries, indexFile.toPath());
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.error("Failed to write maid backup for {}", maidId, e);
        }
    }

    private static void pruneOldBackups(Path maidDirectory, int maxCount) throws IOException {
        File[] files = maidDirectory.toFile()
            .listFiles(
                (parent, name) -> BACKUP_FILE_NAME.matcher(name)
                    .matches());
        if (files == null || files.length <= maxCount) {
            return;
        }
        Arrays.sort(files, Comparator.comparing(File::getName));
        for (int i = 0; i < files.length - maxCount; i++) {
            Files.delete(files[i].toPath());
        }
    }

    private static void writeCompressedAtomically(NBTTagCompound data, Path path) throws IOException {
        Path temporary = Files.createTempFile(
            path.getParent(),
            path.getFileName()
                .toString(),
            ".tmp");
        try {
            try (FileOutputStream output = new FileOutputStream(temporary.toFile())) {
                CompressedStreamTools.writeCompressed(data, output);
            }
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static NBTTagCompound readCompressed(File file) {
        if (!file.isFile()) {
            return null;
        }
        try (FileInputStream input = new FileInputStream(file)) {
            return CompressedStreamTools.readCompressed(input);
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.warn("Failed to read maid backup data {}", file, e);
            return null;
        }
    }

    private static Path backupRoot(World world) {
        if (world == null || world.isRemote) {
            return null;
        }
        WorldServer overworld = DimensionManager.getWorld(0);
        if (overworld == null) {
            return null;
        }
        return new File(
            new File(
                overworld.getSaveHandler()
                    .getWorldDirectory(),
                "data"),
            BACKUP_DIRECTORY).toPath();
    }

    private static UUID parseUuid(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public record IndexEntry(String name, int dimension, double x, double y, double z, long timestamp) {}
}
