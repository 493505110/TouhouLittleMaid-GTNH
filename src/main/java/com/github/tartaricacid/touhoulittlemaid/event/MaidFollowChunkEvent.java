package com.github.tartaricacid.touhoulittlemaid.event;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.world.ChunkWatchEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.network.ServerTasks;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream PersistentEntitySectionManagerMixin. Use the vanilla player-chunk unload path in Forge 1.7.10.
public final class MaidFollowChunkEvent {

    @SubscribeEvent
    public void onUnwatch(ChunkWatchEvent.UnWatch event) {
        if (!(event.player.worldObj instanceof WorldServer world) || !canUnload(world, event.chunk)) {
            return;
        }
        Chunk chunk = world.getChunkFromChunkCoords(event.chunk.chunkXPos, event.chunk.chunkZPos);
        List<EntityMaid> candidates = new ArrayList<>();
        for (List<?> section : chunk.entityLists) {
            for (Object entity : section) {
                if (entity instanceof EntityMaid maid && canFollow(maid)) {
                    candidates.add(maid);
                }
            }
        }
        if (!candidates.isEmpty()) {
            // UnWatch fires before PlayerManager finishes removing the watcher.
            // ServerTasks runs before WorldServer starts unloading chunks.
            ServerTasks.submit(() -> rescue(world, event.chunk, candidates));
        }
    }

    private static void rescue(WorldServer world, ChunkCoordIntPair source, List<EntityMaid> candidates) {
        if (!canUnload(world, source) || world.getPlayerManager()
            .func_152621_a(source.chunkXPos, source.chunkZPos)) {
            return;
        }
        for (EntityMaid maid : candidates) {
            if (!canFollow(maid) || maid.worldObj != world
                || !maid.addedToChunk
                || maid.chunkCoordX != source.chunkXPos
                || maid.chunkCoordZ != source.chunkZPos
                || !(maid.getOwner() instanceof EntityPlayerMP owner)
                || owner.worldObj != world
                || !owner.isEntityAlive()
                || !world.playerEntities.contains(owner)) {
                continue;
            }
            if (maid.teleportToOwner(
                owner,
                destination -> !source.equals(destination) && world.getChunkProvider()
                    .chunkExists(destination.chunkXPos, destination.chunkZPos)
                    && world.getPlayerManager()
                        .func_152621_a(destination.chunkXPos, destination.chunkZPos))) {
                // Update chunk membership before the old chunk queues its entities for removal.
                world.updateEntityWithOptionalForce(maid, false);
                MaidWorldData data = MaidWorldData.get(world);
                if (data != null) {
                    data.track(maid);
                }
            }
        }
    }

    private static boolean canFollow(EntityMaid maid) {
        return maid.isEntityAlive() && maid.isTamed()
            && !maid.isHomeMode()
            && !maid.isSitting()
            && !maid.isSleeping()
            && !maid.getLeashed()
            && maid.ridingEntity == null
            && maid.riddenByEntity == null;
    }

    private static boolean canUnload(WorldServer world, ChunkCoordIntPair cell) {
        if (!world.getChunkProvider()
            .chunkExists(cell.chunkXPos, cell.chunkZPos) || world.getPersistentChunks()
                .containsKey(cell)) {
            return false;
        }
        if (world.provider.canRespawnHere() && DimensionManager.shouldLoadSpawn(world.provider.dimensionId)) {
            ChunkCoordinates spawn = world.getSpawnPoint();
            return Math.abs(cell.chunkXPos * 16 + 8 - spawn.posX) > 128
                || Math.abs(cell.chunkZPos * 16 + 8 - spawn.posZ) > 128;
        }
        return true;
    }
}
