package com.github.tartaricacid.touhoulittlemaid.network;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public class MaidEquipmentMessageHandler implements IMessageHandler<MaidEquipmentMessage, IMessage> {

    @Override
    public IMessage onMessage(MaidEquipmentMessage message, MessageContext context) {
        if (context.side.isClient()) {
            TouhouLittleMaid.PROXY.applyMaidEquipment(message);
        }
        return null;
    }
}
