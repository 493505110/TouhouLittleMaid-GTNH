package com.github.tartaricacid.touhoulittlemaid.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * PORT: upstream {@code network/message/MaidConfigMessage}. Carries the
 * home/pickup/ride flags and the schedule mode; the sub config (backpack,
 * sound, pickup type, door, ...) is a separate int so the two paths stay
 * independent.
 */
public class MaidConfigMessage implements IMessage {

    public int entityId;
    public byte flags;
    public byte schedule;
    public int subConfig;
    public boolean setFlags;
    public boolean setSchedule;
    public boolean setSubConfig;

    public MaidConfigMessage() {}

    public static MaidConfigMessage flags(int entityId, byte flags) {
        MaidConfigMessage message = new MaidConfigMessage();
        message.entityId = entityId;
        message.flags = flags;
        message.setFlags = true;
        return message;
    }

    public static MaidConfigMessage schedule(int entityId, byte schedule) {
        MaidConfigMessage message = new MaidConfigMessage();
        message.entityId = entityId;
        message.schedule = schedule;
        message.setSchedule = true;
        return message;
    }

    public static MaidConfigMessage subConfig(int entityId, int subConfig) {
        MaidConfigMessage message = new MaidConfigMessage();
        message.entityId = entityId;
        message.subConfig = subConfig;
        message.setSubConfig = true;
        return message;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.entityId = buf.readInt();
        this.flags = buf.readByte();
        this.schedule = buf.readByte();
        this.subConfig = buf.readInt();
        byte mask = buf.readByte();
        this.setFlags = (mask & 1) != 0;
        this.setSchedule = (mask & 2) != 0;
        this.setSubConfig = (mask & 4) != 0;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.entityId);
        buf.writeByte(this.flags);
        buf.writeByte(this.schedule);
        buf.writeInt(this.subConfig);
        byte mask = (byte) ((this.setFlags ? 1 : 0) | (this.setSchedule ? 2 : 0) | (this.setSubConfig ? 4 : 0));
        buf.writeByte(mask);
    }
}
