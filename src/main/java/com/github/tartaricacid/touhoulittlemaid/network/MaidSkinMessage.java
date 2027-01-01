package com.github.tartaricacid.touhoulittlemaid.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Skin switch from the model/skin page. */
public class MaidSkinMessage implements IMessage {

    public int entityId;
    public String skinId = "";

    public MaidSkinMessage() {}

    public MaidSkinMessage(int entityId, String skinId) {
        this.entityId = entityId;
        this.skinId = skinId == null ? "" : skinId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.entityId = buf.readInt();
        this.skinId = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.entityId);
        ByteBufUtils.writeUTF8String(buf, this.skinId);
    }
}
