package com.github.tartaricacid.touhoulittlemaid.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** PORT: upstream {@code network/message/ToggleTabMessage}. */
public class MaidToggleTabMessage implements IMessage {

    public int entityId;
    public byte tab;

    public MaidToggleTabMessage() {}

    public MaidToggleTabMessage(int entityId, int tab) {
        this.entityId = entityId;
        this.tab = (byte) tab;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.entityId = buf.readInt();
        this.tab = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.entityId);
        buf.writeByte(this.tab);
    }
}
