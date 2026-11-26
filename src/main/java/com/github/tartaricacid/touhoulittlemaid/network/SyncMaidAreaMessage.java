package com.github.tartaricacid.touhoulittlemaid.network;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemKappaCompass;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// PORT: upstream network/message/SyncMaidAreaMessage — optional integer positions and server-side radii.
public final class SyncMaidAreaMessage implements IMessage {

    public int maidId;
    public int dimension;
    public Area work;
    public Area idle;
    public Area rest;

    public SyncMaidAreaMessage() {}

    public SyncMaidAreaMessage(EntityMaid maid) {
        this.maidId = maid.getEntityId();
        this.dimension = maid.getScheduleDimension();
        this.work = area(maid.getSchedulePoint(ItemKappaCompass.WORK), GeneralConfig.maidWorkRange);
        this.idle = area(maid.getSchedulePoint(ItemKappaCompass.IDLE), GeneralConfig.maidIdleRange);
        this.rest = area(maid.getSchedulePoint(ItemKappaCompass.REST), GeneralConfig.maidSleepRange);
    }

    private static Area area(int[] pos, int radius) {
        return pos == null ? null : new Area(pos[0], pos[1], pos[2], radius);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.maidId = buffer.readInt();
        this.dimension = buffer.readInt();
        this.work = readArea(buffer);
        this.idle = readArea(buffer);
        this.rest = readArea(buffer);
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.maidId);
        buffer.writeInt(this.dimension);
        writeArea(buffer, this.work);
        writeArea(buffer, this.idle);
        writeArea(buffer, this.rest);
    }

    private static Area readArea(ByteBuf buffer) {
        return buffer.readBoolean()
            ? new Area(buffer.readInt(), buffer.readInt(), buffer.readInt(), buffer.readUnsignedByte())
            : null;
    }

    private static void writeArea(ByteBuf buffer, Area area) {
        buffer.writeBoolean(area != null);
        if (area != null) {
            buffer.writeInt(area.x());
            buffer.writeInt(area.y());
            buffer.writeInt(area.z());
            buffer.writeByte(area.radius());
        }
    }

    public record Area(int x, int y, int z, int radius) {}

    public static final class Handler implements IMessageHandler<SyncMaidAreaMessage, IMessage> {

        @Override
        public IMessage onMessage(SyncMaidAreaMessage message, MessageContext context) {
            if (context.side.isClient()) {
                TouhouLittleMaid.PROXY.showMaidArea(message);
            }
            return null;
        }
    }
}
