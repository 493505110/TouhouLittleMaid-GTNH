package com.github.tartaricacid.touhoulittlemaid.network;

import java.nio.charset.StandardCharsets;

import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * PORT: upstream {@code network/message/ChairModelMessage}. Sent from the
 * chair GUI to apply the model and its seating settings.
 */
public class ChairModelMessage implements IMessage {

    private static final int MAX_MODEL_ID_LENGTH = 128;
    private static final int SETTINGS_LENGTH = Float.BYTES + 2;

    private int entityId;
    private String modelId = "";
    private ItemChair.Data settings;

    public ChairModelMessage() {}

    public ChairModelMessage(int entityId, ItemChair.Data settings) {
        this.entityId = entityId;
        this.modelId = settings.getModelId();
        this.settings = settings;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() < 2 * Integer.BYTES) {
            return;
        }
        this.entityId = buf.readInt();
        int length = buf.readInt();
        if (length <= 0 || length > MAX_MODEL_ID_LENGTH || length > buf.readableBytes()) {
            return;
        }
        int trailing = buf.readableBytes() - length;
        if (trailing != 0 && trailing != SETTINGS_LENGTH) {
            return;
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        this.modelId = new String(bytes, StandardCharsets.UTF_8);
        // Earlier clients sent only the model id.
        if (trailing == SETTINGS_LENGTH) {
            this.settings = new ItemChair.Data(this.modelId, buf.readFloat(), buf.readBoolean(), buf.readBoolean());
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.entityId);
        byte[] bytes = this.modelId.getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
        if (this.settings != null) {
            buf.writeFloat(this.settings.getHeight());
            buf.writeBoolean(this.settings.isCanRide());
            buf.writeBoolean(this.settings.isNoGravity());
        }
    }

    public int getEntityId() {
        return this.entityId;
    }

    public String getModelId() {
        return this.modelId;
    }

    public ItemChair.Data getSettings() {
        return this.settings;
    }
}
