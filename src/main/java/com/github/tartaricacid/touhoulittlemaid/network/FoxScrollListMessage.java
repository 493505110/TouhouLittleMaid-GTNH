package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** PORT: upstream FoxScrollMessage — owner-filtered dimension summaries and five-card pages. */
public class FoxScrollListMessage implements IMessage {

    public static final int PAGE_SIZE = 5;
    public NBTTagCompound data = new NBTTagCompound();

    public FoxScrollListMessage() {}

    public FoxScrollListMessage(EntityPlayer player, boolean tombstones, int requestedPage) {
        this(player, tombstones, requestedPage, null);
    }

    public FoxScrollListMessage(EntityPlayer player, boolean tombstones, int requestedPage,
        Integer requestedDimension) {
        MaidWorldData index = MaidWorldData.get(player.worldObj);
        List<MaidWorldData.Entry> owned = index == null ? List.of() : index.list(player, tombstones);
        Map<Integer, Integer> counts = new TreeMap<>();
        for (MaidWorldData.Entry entry : owned) counts.merge(entry.dimension(), 1, Integer::sum);
        Integer dimension = requestedDimension;
        if (dimension == null || !counts.containsKey(dimension)) {
            if (counts.containsKey(player.dimension)) dimension = player.dimension;
            else dimension = counts.isEmpty() ? null
                : counts.keySet()
                    .iterator()
                    .next();
        }
        NBTTagList dimensions = new NBTTagList();
        for (Map.Entry<Integer, Integer> count : counts.entrySet()) {
            NBTTagCompound summary = new NBTTagCompound();
            summary.setInteger("Id", count.getKey());
            summary.setInteger("Count", count.getValue());
            dimensions.appendTag(summary);
        }
        data.setTag("Dimensions", dimensions);
        data.setBoolean("HasDimension", dimension != null);
        data.setInteger("Dimension", dimension == null ? player.dimension : dimension);
        int count = dimension == null ? 0 : counts.get(dimension);
        int pages = Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        data.setInteger("Count", count);
        data.setInteger("Page", page);
        data.setInteger("Pages", pages);
        data.setBoolean("Tombstones", tombstones);
        NBTTagList list = new NBTTagList();
        int offset = 0;
        for (MaidWorldData.Entry entry : owned) {
            if (dimension == null || entry.dimension() != dimension) continue;
            if (offset >= page * PAGE_SIZE && offset < (page + 1) * PAGE_SIZE) {
                NBTTagCompound tag = entry.write();
                tag.removeTag("Owner");
                list.appendTag(tag);
            }
            if (++offset >= (page + 1) * PAGE_SIZE) break;
        }
        data.setTag("Entries", list);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        data = ByteBufUtils.readTag(buf);
        if (data == null) data = new NBTTagCompound();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeTag(buf, data);
    }

    public static class Handler implements IMessageHandler<FoxScrollListMessage, IMessage> {

        @Override
        public IMessage onMessage(FoxScrollListMessage message, MessageContext context) {
            TouhouLittleMaid.PROXY.showFoxScroll(message);
            return null;
        }
    }
}
