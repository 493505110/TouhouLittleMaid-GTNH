package com.github.tartaricacid.touhoulittlemaid.network;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class ItemCooldownMessage implements IMessage {

    private int itemId;
    private int ticks;

    public ItemCooldownMessage() {}

    public ItemCooldownMessage(int itemId, int ticks) {
        this.itemId = itemId;
        this.ticks = ticks;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        itemId = buffer.readInt();
        ticks = buffer.readInt();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(itemId);
        buffer.writeInt(ticks);
    }

    public static class Handler implements IMessageHandler<ItemCooldownMessage, IMessage> {

        @Override
        public IMessage onMessage(ItemCooldownMessage message, MessageContext context) {
            TouhouLittleMaid.PROXY.applyItemCooldown(message.itemId, message.ticks);
            return null;
        }
    }
}
