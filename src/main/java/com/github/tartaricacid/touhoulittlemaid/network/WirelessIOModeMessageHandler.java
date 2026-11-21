package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public class WirelessIOModeMessageHandler implements IMessageHandler<WirelessIOModeMessage, IMessage> {

    @Override
    public IMessage onMessage(WirelessIOModeMessage message, MessageContext context) {
        EntityPlayerMP player = context.getServerHandler().playerEntity;
        if (player == null) {
            return null;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (!ItemWirelessIO.isWirelessIO(held)) {
            return null;
        }
        ItemWirelessIO.setMode(held, message.maidToChest);
        ItemWirelessIO.setFilterMode(held, message.blacklist);
        return null;
    }
}
