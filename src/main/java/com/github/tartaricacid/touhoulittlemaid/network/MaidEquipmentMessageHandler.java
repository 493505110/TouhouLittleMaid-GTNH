package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public class MaidEquipmentMessageHandler implements IMessageHandler<MaidEquipmentMessage, IMessage> {

    @Override
    public IMessage onMessage(MaidEquipmentMessage message, MessageContext context) {
        if (!context.side.isClient()) {
            return null;
        }
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null || player.worldObj == null) {
            return null;
        }
        Entity entity = player.worldObj.getEntityByID(message.entityId);
        if (!(entity instanceof EntityMaid)) {
            return null;
        }
        MaidInventory inventory = ((EntityMaid) entity).getMaidInventory();
        for (int slot = 0; slot < MaidInventory.EQUIPMENT_SLOTS; slot++) {
            inventory.setInventorySlotContents(slot, message.stacks[slot]);
        }
        return null;
    }
}
