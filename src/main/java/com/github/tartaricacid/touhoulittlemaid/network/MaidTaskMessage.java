package com.github.tartaricacid.touhoulittlemaid.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * PORT: upstream {@code network/message/MaidTaskMessage}. The client picks a
 * task in the task list and the server applies it, then opens the task config
 * page like upstream does.
 */
public class MaidTaskMessage implements IMessage {

    public int entityId;
    public String taskId = "";

    public MaidTaskMessage() {}

    public MaidTaskMessage(int entityId, String taskId) {
        this.entityId = entityId;
        this.taskId = taskId == null ? "" : taskId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.entityId = buf.readInt();
        this.taskId = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.entityId);
        ByteBufUtils.writeUTF8String(buf, this.taskId);
    }
}
