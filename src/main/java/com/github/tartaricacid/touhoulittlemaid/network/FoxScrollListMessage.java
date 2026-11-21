package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.List;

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

public class FoxScrollListMessage implements IMessage {

    public static final int PAGE_SIZE = 7;
    public NBTTagCompound data = new NBTTagCompound();

    public FoxScrollListMessage() {}

    public FoxScrollListMessage(EntityPlayer player, boolean tombstones, int requestedPage) {
        MaidWorldData index = MaidWorldData.get(player.worldObj);
        List<MaidWorldData.Entry> entries = index == null ? java.util.Collections.emptyList()
            : index.list(player, tombstones);
        int pages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        data.setInteger("Page", page);
        data.setInteger("Pages", pages);
        data.setBoolean("Tombstones", tombstones);
        NBTTagList list = new NBTTagList();
        for (int i = page * PAGE_SIZE; i < entries.size() && i < (page + 1) * PAGE_SIZE; i++) {
            NBTTagCompound entry = entries.get(i)
                .write();
            entry.removeTag("Owner");
            list.appendTag(entry);
        }
        data.setTag("Entries", list);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        data = ByteBufUtils.readTag(buf);
        if (data == null) {
            data = new NBTTagCompound();
        }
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
