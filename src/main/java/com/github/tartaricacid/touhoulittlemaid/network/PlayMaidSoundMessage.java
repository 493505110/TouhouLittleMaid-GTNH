package com.github.tartaricacid.touhoulittlemaid.network;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// MIT. PORT: upstream network/message/PlayMaidSoundMessage — the resolved event name includes the voice-pack ID.
public final class PlayMaidSoundMessage implements IMessage {

    private int entityId;
    private String soundName = "";

    public PlayMaidSoundMessage() {}

    public PlayMaidSoundMessage(int entityId, String soundName) {
        this.entityId = entityId;
        this.soundName = soundName;
    }

    public int getEntityId() {
        return entityId;
    }

    public String getSoundName() {
        return soundName;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        entityId = buffer.readInt();
        soundName = ByteBufUtils.readUTF8String(buffer);
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(entityId);
        ByteBufUtils.writeUTF8String(buffer, soundName);
    }

    public static void sendToNearby(EntityMaid maid, String soundName) {
        CommonProxy.NETWORK.sendToAllAround(
            new PlayMaidSoundMessage(maid.getEntityId(), soundName),
            new NetworkRegistry.TargetPoint(maid.dimension, maid.posX, maid.posY, maid.posZ, 16));
    }

    public static final class Handler implements IMessageHandler<PlayMaidSoundMessage, IMessage> {

        @Override
        public IMessage onMessage(PlayMaidSoundMessage message, MessageContext context) {
            if (context.side.isClient()) {
                TouhouLittleMaid.PROXY.playMaidSound(message.entityId, message.soundName);
            }
            return null;
        }
    }
}
