package com.github.tartaricacid.touhoulittlemaid.util;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code world/data/MaidWorldData.java}. Upstream keeps a
 * persistent per-player maid index so a servant bell or fox scroll can locate
 * maids in unloaded chunks. The 1.7.10 port scans the loaded entity lists of
 * every dimension instead; maids in unloaded chunks are not found yet.
 */
public final class MaidWorldHelper {

    private MaidWorldHelper() {}

    public static List<EntityMaid> findAll(EntityPlayer owner) {
        List<EntityMaid> result = new ArrayList<>();
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) {
            return result;
        }
        for (WorldServer world : server.worldServers) {
            for (Object obj : world.loadedEntityList) {
                if (!(obj instanceof EntityMaid)) {
                    continue;
                }
                EntityMaid maid = (EntityMaid) obj;
                if (maid.isEntityAlive() && maid.isOwnedBy(owner)) {
                    result.add(maid);
                }
            }
        }
        return result;
    }

    public static EntityMaid findById(EntityPlayer owner, UUID uuid) {
        for (Entity entity : findAll(owner)) {
            if (entity.getUniqueID()
                .equals(uuid)) {
                return (EntityMaid) entity;
            }
        }
        return null;
    }
}
