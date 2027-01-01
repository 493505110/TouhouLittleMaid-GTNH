package com.github.tartaricacid.touhoulittlemaid.network;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class SyncPowerMessage implements IMessage {

    private float power;

    public SyncPowerMessage() {}

    public SyncPowerMessage(float power) {
        this.power = power;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.power = buffer.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeFloat(this.power);
    }

    public static class Handler implements IMessageHandler<SyncPowerMessage, IMessage> {

        @Override
        public IMessage onMessage(SyncPowerMessage message, MessageContext context) {
            TouhouLittleMaid.PROXY.applyPlayerPower(message.power);
            return null;
        }
    }
}
