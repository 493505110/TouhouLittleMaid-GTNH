package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;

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
        ServerTasks.submit(() -> openTab(message, player));
        return null;
    }

    private static void openTab(MaidToggleTabMessage message, EntityPlayerMP player) {
        if (player.isDead || !player.worldObj.playerEntities.contains(player)) {
            return;
        }
        Entity entity = player.worldObj.getEntityByID(message.entityId);
        if (!(entity instanceof EntityMaid maid)) {
            return;
        }
        if (!maid.isEntityAlive() || !maid.isOwnedBy(player) || player.getDistanceSqToEntity(maid) > 64.0D) {
            return;
        }
        if (message.tab != MaidGuiHandler.BACKPACK && message.tab != MaidGuiHandler.BAUBLE
            && (message.tab < MaidGuiHandler.MAIN || message.tab > MaidGuiHandler.MAID_CONFIG)) {
            return;
        }
        maid.openMaidGui(player, message.tab);
    }
}
