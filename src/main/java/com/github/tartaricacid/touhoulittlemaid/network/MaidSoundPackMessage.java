package com.github.tartaricacid.touhoulittlemaid.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** PORT: upstream {@code SetMaidSoundIdMessage} — selects the entity's voice pack. */
public class MaidSoundPackMessage implements IMessage {

    public int entityId;
    public String packId = "";

    public MaidSoundPackMessage() {}

    public MaidSoundPackMessage(int entityId, String packId) {
        this.entityId = entityId;
        this.packId = packId == null ? "" : packId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.entityId = buf.readInt();
        this.packId = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.entityId);
        ByteBufUtils.writeUTF8String(buf, this.packId);
    }
}
