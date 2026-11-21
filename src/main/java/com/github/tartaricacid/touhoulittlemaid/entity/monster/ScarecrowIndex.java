package com.github.tartaricacid.touhoulittlemaid.entity.monster;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;

// PORT: upstream InitPoi#SCARECROW — index loaded chunks on demand, including old saves.
public final class ScarecrowIndex {

    private static final Map<Chunk, Set<Integer>> POSITIONS = new WeakHashMap<>();

    private ScarecrowIndex() {}

    public static void blockChanged(World world, int x, int y, int z, boolean added) {
        if (world.isRemote) {
            return;
        }
        Set<Integer> entries = POSITIONS.get(world.getChunkFromBlockCoords(x, z));
        if (entries != null) {
            int position = encode(x & 15, y, z & 15);
            if (added) {
                entries.add(position);
            } else {
                entries.remove(position);
            }
        }
    }

    public static boolean isProtected(World world, int x, int y, int z, int range) {
        for (int cx = (x - range) >> 4; cx <= (x + range) >> 4; cx++) {
            for (int cz = (z - range) >> 4; cz <= (z + range) >> 4; cz++) {
                if (!world.getChunkProvider()
                    .chunkExists(cx, cz)) {
                    continue;
                }
                Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
                for (int position : POSITIONS.computeIfAbsent(chunk, ScarecrowIndex::scan)) {
                    int sx = position & 15;
                    int sy = position >> 8;
                    int sz = (position >> 4) & 15;
                    if (Math.abs(x - ((cx << 4) + sx)) <= range && Math.abs(z - ((cz << 4) + sz)) <= range
                        && Math.abs(y - sy) <= range
                        && (chunk.getBlockMetadata(sx, sy, sz) & 8) == 0
                        && chunk.getBlock(sx, sy + 1, sz) == ModBlocks.SCARECROW
                        && (chunk.getBlockMetadata(sx, sy + 1, sz) & 8) != 0) {
                        return true;
                    }
                }
            }
        }
        return false;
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
                        if (section.getBlockByExtId(x, y, z) == ModBlocks.SCARECROW) {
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
