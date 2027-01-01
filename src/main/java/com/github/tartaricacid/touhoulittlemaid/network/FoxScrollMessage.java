package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.item.ItemFoxScroll;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFoxScroll.TrackInfo;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** PORT: upstream SetScrollData — resolve the UUID against the current held scroll and owner index. */
public class FoxScrollMessage implements IMessage {

    private int page;
    private int requestId;
    private String selected = "";
    private Integer dimension;

    public FoxScrollMessage() {}

    public FoxScrollMessage(int page, String selected) {
        this(page, selected, null);
    }

    public FoxScrollMessage(int page, String selected, Integer dimension) {
        this(page, selected, dimension, 0);
    }

    public FoxScrollMessage(int page, String selected, Integer dimension, int requestId) {
        this.requestId = requestId;
        this.page = page;
        this.selected = selected == null ? "" : selected;
        this.dimension = dimension;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        page = buf.readInt();
        selected = ByteBufUtils.readUTF8String(buf);
        dimension = buf.readBoolean() ? buf.readInt() : null;
        requestId = buf.isReadable() ? buf.readInt() : 0;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(page);
        ByteBufUtils.writeUTF8String(buf, selected);
        buf.writeBoolean(dimension != null);
        if (dimension != null) buf.writeInt(dimension);
        if (requestId != 0) buf.writeInt(requestId);
    }

    public static class Handler implements IMessageHandler<FoxScrollMessage, IMessage> {

        @Override
        public IMessage onMessage(FoxScrollMessage message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            ServerTasks.submit(() -> {
                if (!player.isDead && player.worldObj.playerEntities.contains(player)) {
                    IMessage reply = handle(message, player);
                    if (reply != null) {
                        com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy.NETWORK.sendTo(reply, player);
                    }
                }
            });
            return null;
        }

        private IMessage handle(FoxScrollMessage message, EntityPlayerMP player) {
            ItemStack held = player.getHeldItem();
            if (held == null || !(held.getItem() instanceof ItemFoxScroll scroll)) return null;
            MaidWorldData data = MaidWorldData.get(player.worldObj);
            if (data == null) return null;
            if (!message.selected.isEmpty()) {
                if (message.selected.length() != 36) return null;
                UUID id;
                try {
                    id = UUID.fromString(message.selected);
                } catch (IllegalArgumentException e) {
                    return null;
                }
                for (MaidWorldData.Entry target : data.list(player, !scroll.isRed())) {
                    if (target.id()
                        .equals(id) && (message.dimension == null || target.dimension() == message.dimension)) {
                        ItemFoxScroll.setTrackInfo(
                            held,
                            new TrackInfo(
                                target.dimension(),
                                MathHelper.floor_double(target.x()),
                                MathHelper.floor_double(target.y()),
                                MathHelper.floor_double(target.z())));
                        player.inventory.markDirty();
                        return null;
                    }
                }
                player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.fox_scroll.no_result"));
                return null;
            }
            FoxScrollListMessage reply = new FoxScrollListMessage(
                player,
                !scroll.isRed(),
                message.page,
                message.dimension);
            reply.data.setInteger("RequestId", message.requestId);
            return reply;
        }
    }
}
