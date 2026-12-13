package com.github.tartaricacid.touhoulittlemaid.entity.monster;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;

// PORT: upstream MaidPoiManager and PoiManager#getInSquare — only lower halves, no vertical limit.
public final class ScarecrowIndex extends WorldSavedData {

    private static final String NAME = "touhou_little_maid_scarecrows";
    private final Map<ChunkCoordIntPair, Set<Integer>> positions = new HashMap<>();
    private final Set<Chunk> scanned = Collections.newSetFromMap(new WeakHashMap<>());

    public ScarecrowIndex(String name) {
        super(name);
    }

    private static ScarecrowIndex get(World world) {
        ScarecrowIndex index = (ScarecrowIndex) world.perWorldStorage.loadData(ScarecrowIndex.class, NAME);
        if (index == null) {
            index = new ScarecrowIndex(NAME);
            world.perWorldStorage.setData(NAME, index);
        }
        return index;
    }

    public static void blockChanged(World world, int x, int y, int z, boolean added) {
        if (world.isRemote) {
            return;
        }
        ScarecrowIndex index = get(world);
        ChunkCoordIntPair key = new ChunkCoordIntPair(x >> 4, z >> 4);
        int position = encode(x & 15, y, z & 15);
        if (added && (world.getBlockMetadata(x, y, z) & 8) == 0) {
            if (index.positions.computeIfAbsent(key, k -> new HashSet<>())
                .add(position)) index.markDirty();
        } else {
            Set<Integer> entries = index.positions.get(key);
            if (entries != null && entries.remove(position)) {
                if (entries.isEmpty()) index.positions.remove(key);
                index.markDirty();
            }
        }
    }

    public static boolean isProtected(World world, int x, int y, int z, int range) {
        if (world.isRemote || range < 0) return false;
        ScarecrowIndex index = get(world);
        // Large configured radii must not enumerate billions of empty chunk coordinates.
        if (range > 128 && world instanceof WorldServer server) {
            for (Chunk chunk : server.theChunkProviderServer.loadedChunks) {
                ChunkCoordIntPair key = new ChunkCoordIntPair(chunk.xPosition, chunk.zPosition);
                if (Math.abs((long) key.getCenterXPos() - x) <= range + 8L
                    && Math.abs((long) key.getCenterZPosition() - z) <= range + 8L) {
                    index.refresh(key, chunk);
                }
            }
            for (ChunkCoordIntPair key : index.positions.keySet()) {
                if (index.contains(key, x, z, range)) return true;
            }
            return false;
        }
        for (int cx = (int) (((long) x - range) >> 4); cx <= ((long) x + range) >> 4; cx++) {
            for (int cz = (int) (((long) z - range) >> 4); cz <= ((long) z + range) >> 4; cz++) {
                ChunkCoordIntPair key = new ChunkCoordIntPair(cx, cz);
                if (world.getChunkProvider()
                    .chunkExists(cx, cz)) {
                    index.refresh(key, world.getChunkFromChunkCoords(cx, cz));
                }
                if (index.contains(key, x, z, range)) return true;
            }
        }
        return false;
    }

    private boolean contains(ChunkCoordIntPair key, int x, int z, int range) {
        Set<Integer> entries = positions.get(key);
        if (entries == null) return false;
        for (int pos : entries) {
            if (Math.abs(key.chunkXPos * 16L + (pos & 15) - x) <= range
                && Math.abs(key.chunkZPos * 16L + ((pos >> 4) & 15) - z) <= range) return true;
        }
        return false;
    }

    // Import old saves on first query and reconcile persisted positions when a chunk reloads.
    private void refresh(ChunkCoordIntPair key, Chunk chunk) {
        if (!scanned.add(chunk)) return;
        Set<Integer> entries = scan(chunk);
        if (entries.isEmpty()) {
            if (positions.remove(key) != null) markDirty();
        } else if (!entries.equals(positions.put(key, entries))) {
            markDirty();
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        int count = 0;
        for (Set<Integer> entries : positions.values()) count += entries.size();
        int[] data = new int[count * 3];
        int i = 0;
        for (Map.Entry<ChunkCoordIntPair, Set<Integer>> entry : positions.entrySet()) {
            for (int pos : entry.getValue()) {
                data[i++] = entry.getKey().chunkXPos;
                data[i++] = entry.getKey().chunkZPos;
                data[i++] = pos;
            }
        }
        tag.setIntArray("Positions", data);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        positions.clear();
        scanned.clear();
        int[] data = tag.getIntArray("Positions");
        for (int i = 0; i + 2 < data.length; i += 3) {
            ChunkCoordIntPair key = new ChunkCoordIntPair(data[i], data[i + 1]);
            positions.computeIfAbsent(key, k -> new HashSet<>())
                .add(data[i + 2]);
        }
    }

    private static Set<Integer> scan(Chunk chunk) {
        Set<Integer> entries = new HashSet<>();
        for (ExtendedBlockStorage section : chunk.getBlockStorageArray()) {
            if (section == null || section.isEmpty()) {
                continue;
            }
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        if (section.getBlockByExtId(x, y, z) == ModBlocks.SCARECROW
                            && (chunk.getBlockMetadata(x, y + section.getYLocation(), z) & 8) == 0) {
                            entries.add(encode(x, y + section.getYLocation(), z));
                        }
                    }
                }
            }
        }
        return entries;
    }

    private static int encode(int x, int y, int z) {
        return x | (z << 4) | (y << 8);
    }
}
