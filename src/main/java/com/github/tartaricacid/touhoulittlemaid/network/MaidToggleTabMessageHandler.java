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
        if (message.tab == MaidGuiHandler.MAIN) {
            maid.openMaidGui(player);
            return;
        }
        int type = 0;
        if (message.tab == MaidGuiHandler.BACKPACK) {
            IMaidBackpack backpack = maid.getMaidBackpackType();
            if (backpack == null || backpack.getItem() == null) {
                return;
            }
            type = Item.getIdFromItem(backpack.getItem());
        } else if (message.tab == MaidGuiHandler.BAUBLE) {
            type = maid.getBaubleInventory()
                .getUnlockedSlots();
        } else if (message.tab < MaidGuiHandler.MAIN || message.tab > MaidGuiHandler.MAID_CONFIG) {
            return;
        }
        int guiId = message.tab == MaidGuiHandler.TASK_CONFIG ? MaidGuiHandler.taskConfigId(maid) : message.tab;
        player.openGui(TouhouLittleMaid.INSTANCE, guiId, player.worldObj, maid.getEntityId(), type, 0);
    }
}
