package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.LinkedHashMap;
import java.util.Map;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.misc.MonsterType;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Server snapshot for the attack configuration window. */
public final class MaidAttackListMessage implements IMessage {

    private int windowId;
    private int maidId;
    private Map<String, MonsterType> entries;

    public MaidAttackListMessage() {}

    public MaidAttackListMessage(int windowId, int maidId, Map<String, MonsterType> entries) {
        this.windowId = windowId;
        this.maidId = maidId;
        this.entries = entries;
    }

    public boolean matches(int windowId, int maidId) {
        return this.windowId == windowId && this.maidId == maidId;
    }

    public Map<String, MonsterType> entries() {
        return this.entries;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
        this.maidId = buf.readInt();
        int count = buf.readInt();
        if (count < 0 || count > buf.readableBytes() / 3) {
            throw new IllegalArgumentException("Invalid maid attack list size");
        }
        MonsterType[] types = MonsterType.values();
        Map<String, MonsterType> decoded = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            String id = ByteBufUtils.readUTF8String(buf);
            int type = buf.readUnsignedByte();
            if (type >= types.length) {
                throw new IllegalArgumentException("Invalid maid attack list type");
            }
            decoded.put(id, types[type]);
        }
        this.entries = Map.copyOf(decoded);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        buf.writeInt(this.maidId);
        buf.writeInt(this.entries.size());
        this.entries.forEach((id, type) -> {
            ByteBufUtils.writeUTF8String(buf, id);
            buf.writeByte(type.ordinal());
        });
    }

    public static class Handler implements IMessageHandler<MaidAttackListMessage, IMessage> {

        @Override
        public IMessage onMessage(MaidAttackListMessage message, MessageContext context) {
            TouhouLittleMaid.PROXY.applyMaidAttackList(message);
            return null;
        }
    }
}
