package com.github.tartaricacid.touhoulittlemaid.network;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Client notification for a maid crossing a gomoku difficulty rank. */
public final class GomokuRankUpMessage implements IMessage {

    private int maidId;

    public GomokuRankUpMessage() {}

    public GomokuRankUpMessage(int maidId) {
        this.maidId = maidId;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.maidId = buffer.readInt();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.maidId);
    }

    public static final class Handler implements IMessageHandler<GomokuRankUpMessage, IMessage> {

        @Override
        public IMessage onMessage(GomokuRankUpMessage message, MessageContext context) {
            TouhouLittleMaid.PROXY.showGomokuRankUp(message.maidId);
            return null;
        }
    }
}
