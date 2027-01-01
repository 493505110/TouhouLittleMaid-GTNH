package com.github.tartaricacid.touhoulittlemaid.util;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;

/**
 * PORT: upstream {@code world/data/MaidWorldData.java}. Upstream keeps a
 * persistent per-player maid index so a servant bell or fox scroll can locate
 * maids in unloaded chunks. The 1.7.10 port combines loaded entities with a persistent per-world index;
 * indexed chunk locations are loaded on demand to resolve an owned entity.
 */
public final class MaidWorldHelper {

    private MaidWorldHelper() {}

    public static void visit(net.minecraft.entity.player.EntityPlayerMP player, Entity target) {
        if (target.worldObj != player.worldObj && target.worldObj instanceof WorldServer destination) {
            MinecraftServer.getServer()
                .getConfigurationManager()
                .transferPlayerToDimension(player, target.dimension, new net.minecraft.world.Teleporter(destination) {

                    @Override
                    public void placeInPortal(Entity entity, double x, double y, double z, float yaw) {
                        entity.setLocationAndAngles(
                            target.posX,
                            target.posY,
                            target.posZ,
                            entity.rotationYaw,
                            entity.rotationPitch);
                    }
                });
        }
        player.setPositionAndUpdate(target.posX, target.posY, target.posZ);
        player.fallDistance = 0;
    }

    public static List<EntityMaid> findAll(EntityPlayer owner) {
        List<EntityMaid> result = new ArrayList<>();
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) {
            return result;
        }
        for (WorldServer world : server.worldServers) {
            if (world == null) {
                continue;
            }
            for (Object obj : world.loadedEntityList) {
                if (!(obj instanceof EntityMaid)) {
                    continue;
                }
                EntityMaid maid = (EntityMaid) obj;
                // EntityTameable#getOwner resolves through its own World.playerEntities list,
                // so isOwnedBy(owner) is false when an owner is in another dimension.
                if (maid.isEntityAlive() && owner.getUniqueID()
                    .toString()
                    .equals(maid.func_152113_b())) {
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
        MaidWorldData data = MaidWorldData.get(owner.worldObj);
        Entity entity = data == null ? null : data.resolve(owner, uuid, false);
        return entity instanceof EntityMaid ? (EntityMaid) entity : null;
    }
}
