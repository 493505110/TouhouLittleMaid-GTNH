package com.github.tartaricacid.touhoulittlemaid.network;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class SyncMaidCountMessage implements IMessage {

    private int count;
    private int limit;

    public SyncMaidCountMessage() {}

    public SyncMaidCountMessage(int count, int limit) {
        this.count = count;
        this.limit = limit;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        count = buffer.readInt();
        limit = buffer.readInt();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(count);
        buffer.writeInt(limit);
    }

    public static class Handler implements IMessageHandler<SyncMaidCountMessage, IMessage> {

        @Override
        public IMessage onMessage(SyncMaidCountMessage message, MessageContext context) {
            TouhouLittleMaid.PROXY.applyMaidCount(message.count, message.limit);
            return null;
        }
    }
}
