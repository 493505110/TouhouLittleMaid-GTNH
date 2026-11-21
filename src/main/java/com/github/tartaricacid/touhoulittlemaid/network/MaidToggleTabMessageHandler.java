package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public class MaidToggleTabMessageHandler implements IMessageHandler<MaidToggleTabMessage, IMessage> {

    @Override
    public IMessage onMessage(MaidToggleTabMessage message, MessageContext context) {
        EntityPlayerMP player = context.getServerHandler().playerEntity;
        if (player == null) {
            return null;
        }
        Entity entity = player.worldObj.getEntityByID(message.entityId);
        if (!(entity instanceof EntityMaid)) {
            return null;
        }
        EntityMaid maid = (EntityMaid) entity;
        if (!maid.isEntityAlive() || !maid.isOwnedBy(player) || player.getDistanceSqToEntity(maid) > 64.0D) {
            return null;
        }
        int type = 0;
        if (message.tab == MaidGuiHandler.BACKPACK) {
            IMaidBackpack backpack = maid.getMaidBackpackType();
            if (backpack == null || backpack.getItem() == null) {
                return null;
            }
            type = Item.getIdFromItem(backpack.getItem());
        } else if (message.tab < MaidGuiHandler.MAIN || message.tab > MaidGuiHandler.MAID_CONFIG) {
            return null;
        }
        player.openGui(TouhouLittleMaid.INSTANCE, message.tab, player.worldObj, maid.getEntityId(), type, 0);
        return null;
    }
}
