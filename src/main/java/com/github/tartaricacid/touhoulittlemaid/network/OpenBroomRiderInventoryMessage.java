package com.github.tartaricacid.touhoulittlemaid.network;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// PORT: upstream network/message/OpenPlayerInventoryMessage — fall back to the rider's vanilla GUI.
public final class OpenBroomRiderInventoryMessage implements IMessage {

    private int broomId = -1;

    public OpenBroomRiderInventoryMessage() {}

    public OpenBroomRiderInventoryMessage(int broomId) {
        this.broomId = broomId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() == Integer.BYTES) {
            broomId = buf.readInt();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(broomId);
    }

    public static class Handler implements IMessageHandler<OpenBroomRiderInventoryMessage, IMessage> {

        @Override
        public IMessage onMessage(OpenBroomRiderInventoryMessage message, MessageContext ctx) {
            TouhouLittleMaid.PROXY.openBroomRiderInventory(message.broomId);
            return null;
        }
    }
}
