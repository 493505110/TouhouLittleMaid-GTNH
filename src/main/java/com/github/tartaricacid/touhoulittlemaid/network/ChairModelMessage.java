package com.github.tartaricacid.touhoulittlemaid.network;

import java.nio.charset.StandardCharsets;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * PORT: upstream {@code network/message/ChairModelMessage}. Sent from the
 * chair GUI to change the entity's model id.
 */
public class ChairModelMessage implements IMessage {

    private int entityId;
    private String modelId = "";

    public ChairModelMessage() {}

    public ChairModelMessage(int entityId, String modelId) {
        this.entityId = entityId;
        this.modelId = modelId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.entityId = buf.readInt();
        int length = buf.readInt();
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        this.modelId = new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.entityId);
        byte[] bytes = this.modelId.getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    public int getEntityId() {
        return this.entityId;
    }

    public String getModelId() {
        return this.modelId;
    }
}
