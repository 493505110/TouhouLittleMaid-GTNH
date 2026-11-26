package com.github.tartaricacid.touhoulittlemaid.network;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Client warning shown when configured schedule positions prevent home mode. */
public final class HomeModeWarningMessage implements IMessage {

    private String translationKey = "";

    public HomeModeWarningMessage() {}

    public HomeModeWarningMessage(String translationKey) {
        this.translationKey = translationKey;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.translationKey = ByteBufUtils.readUTF8String(buffer);
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, this.translationKey);
    }

    public static final class Handler implements IMessageHandler<HomeModeWarningMessage, IMessage> {

        @Override
        public IMessage onMessage(HomeModeWarningMessage message, MessageContext context) {
            TouhouLittleMaid.PROXY.showHomeModeWarning(message.translationKey);
            return null;
        }
    }
}
