package com.github.tartaricacid.touhoulittlemaid.world.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.world.ChunkEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream world/data/MaidWorldData -- shared overworld WorldSavedData replaces SavedData.
public class MaidWorldData extends WorldSavedData {

    private static final String ID = "touhou_little_maid_index";
    private final Map<UUID, Entry> entries = new LinkedHashMap<>();

    public MaidWorldData(String name) {
        super(name);
    }

    public static MaidWorldData get(World world) {
        if (world == null || world.isRemote) {
            return null;
        }
        WorldServer overworld = DimensionManager.getWorld(0);
        if (overworld == null) {
            return null;
        }
        MaidWorldData data = (MaidWorldData) overworld.mapStorage.loadData(MaidWorldData.class, ID);
        if (data == null) {
            data = new MaidWorldData(ID);
            overworld.mapStorage.setData(ID, data);
        }
        return data;
    }

    public void track(Entity entity) {
        String owner;
        String name;
        boolean tombstone;
        if (entity instanceof EntityMaid maid) {
            owner = maid.func_152113_b();
            name = maid.getCommandSenderName();
            tombstone = false;
        } else if (entity instanceof EntityTombstone tomb) {
            owner = tomb.getOwnerId();
            name = tomb.getMaidName();
            tombstone = true;
        } else {
            return;
        }
        if (entity.isDead || !entity.isEntityAlive() || owner == null || owner.isEmpty()) {
            remove(entity.getUniqueID());
            return;
        }
        Entry entry = new Entry(
            entity.getUniqueID(),
            owner,
            name,
            tombstone,
            entity.dimension,
            entity.posX,
            entity.posY,
            entity.posZ);
        if (entry.valid() && !entry.equals(entries.put(entry.id(), entry))) {
            markDirty();
        }
    }

    public void remove(UUID id) {
        if (entries.remove(id) != null) {
            markDirty();
        }
    }

    public List<Entry> list(EntityPlayer owner, boolean tombstones) {
        List<Entry> result = new ArrayList<>();
        String ownerId = owner.getUniqueID()
            .toString();
        for (Entry entry : entries.values()) {
            if (entry.tombstone() == tombstones && entry.owner()
                .equals(ownerId)) {
                result.add(entry);
            }
        }
        return result;
    }

    // A miss during an unload write cannot invalidate the index or authorize a duplicate release.
    private static boolean loadIndexedChunk(WorldServer world, Entry entry) {
        int x = (int) Math.floor(entry.x()) >> 4;
        int z = (int) Math.floor(entry.z()) >> 4;
        var provider = world.theChunkProviderServer;
        if (!provider.chunkExists(x, z) && provider.currentChunkLoader instanceof ChunkWriteStatus status
            && status.tlmWriteState(new ChunkCoordIntPair(x, z)) != ChunkWriteStatus.State.IDLE) {
            return false;
        }
        provider.loadChunk(x, z);
        return provider.chunkExists(x, z);
    }

    public Entity resolve(EntityPlayer owner, UUID id, boolean tombstone) {
        Entry entry = entries.get(id);
        if (entry == null || entry.tombstone() != tombstone
            || !entry.owner()
                .equals(
                    owner.getUniqueID()
                        .toString())) {
            return null;
        }
        if (!DimensionManager.isDimensionRegistered(entry.dimension())) {
            return null;
        }
        if (DimensionManager.getWorld(entry.dimension()) == null) {
            DimensionManager.initDimension(entry.dimension());
        }
        WorldServer world = DimensionManager.getWorld(entry.dimension());
        if (world == null) {
            return null;
        }
        // Explicit lookup must also work when the server disables implicit chunk loading.
        if (!loadIndexedChunk(world, entry)) return null;
        for (Object candidate : world.loadedEntityList) {
            if (candidate instanceof Entity entity && !entity.isDead
                && entity.getUniqueID()
                    .equals(id)) {
                // EntityTameable#getOwner only searches the maid's dimension. Verify the live
                // owner UUID as well as the index, even when the requester is in another world.
                if (entity instanceof EntityMaid maid && !tombstone
                    && maid.isEntityAlive()
                    && entry.owner()
                        .equals(maid.func_152113_b())
                    || entity instanceof EntityTombstone tomb && tombstone && tomb.isOwner(owner)) {
                    track(entity);
                    return entity;
                }
                break;
            }
        }
        remove(id);
        return null;
    }

    /** Loads the last known chunk before a stored maid is released, including when its owner is offline. */
    public boolean hasLiveMaid(UUID id) {
        Entry entry = entries.get(id);
        if (entry == null || entry.tombstone()) {
            return false;
        }
        if (!DimensionManager.isDimensionRegistered(entry.dimension())) {
            return true;
        }
        if (DimensionManager.getWorld(entry.dimension()) == null) {
            DimensionManager.initDimension(entry.dimension());
        }
        WorldServer world = DimensionManager.getWorld(entry.dimension());
        if (world == null) {
            // A temporarily unavailable dimension does not prove that the original maid is gone.
            return true;
        }
        if (!loadIndexedChunk(world, entry)) return true;
        for (Object candidate : world.loadedEntityList) {
            if (candidate instanceof EntityMaid maid && !maid.isDead
                && maid.getUniqueID()
                    .equals(id)) {
                track(maid);
                return true;
            }
        }
        remove(id);
        return false;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        entries.clear();
        NBTTagList list = tag.getTagList("Entries", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            Entry entry = Entry.read(list.getCompoundTagAt(i));
            if (entry != null && entry.valid()) {
                entries.put(entry.id(), entry);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Entry entry : entries.values()) {
            list.appendTag(entry.write());
        }
        tag.setTag("Entries", list);
    }

    public record Entry(UUID id, String owner, String name, boolean tombstone, int dimension, double x, double y,
        double z) {

        private boolean valid() {
            return Double.isFinite(x) && Double.isFinite(y)
                && Double.isFinite(z)
                && Math.abs(x) < 30000000
                && Math.abs(z) < 30000000
                && y > -64
                && y < 4096;
        }

        public NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Id", id.toString());
            tag.setString("Owner", owner);
            tag.setString("Name", name);
            tag.setBoolean("Tombstone", tombstone);
            tag.setInteger("Dimension", dimension);
            tag.setDouble("X", x);
            tag.setDouble("Y", y);
            tag.setDouble("Z", z);
            return tag;
        }

        public static Entry read(NBTTagCompound tag) {
            try {
                return new Entry(
                    UUID.fromString(tag.getString("Id")),
                    tag.getString("Owner"),
                    tag.getString("Name"),
                    tag.getBoolean("Tombstone"),
                    tag.getInteger("Dimension"),
                    tag.getDouble("X"),
                    tag.getDouble("Y"),
                    tag.getDouble("Z"));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    public static class Tracker {

        @SubscribeEvent
        public void join(EntityJoinWorldEvent event) {
            MaidWorldData data = get(event.world);
            if (data != null) {
                data.track(event.entity);
            }
        }

        @SubscribeEvent
        public void unload(ChunkEvent.Unload event) {
            MaidWorldData data = get(event.world);
            if (data != null) {
                for (List<?> list : event.getChunk().entityLists) {
                    for (Object entity : list) {
                        data.track((Entity) entity);
                    }
                }
            }
        }
    }
}
