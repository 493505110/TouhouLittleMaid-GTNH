package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

/**
 * Applies a chair model change sent from {@code GuiChair}. Only the chair
 * owner (or an unowned chair) may change the model.
 */
public class ChairModelMessageHandler implements IMessageHandler<ChairModelMessage, IMessage> {

    @Override
    public IMessage onMessage(ChairModelMessage message, MessageContext ctx) {
        EntityPlayerMP player = ctx.getServerHandler().playerEntity;
        if (player == null) {
            return null;
        }
        Entity entity = player.worldObj.getEntityByID(message.getEntityId());
        if (!(entity instanceof EntityChair)) {
            return null;
        }
        EntityChair chair = (EntityChair) entity;
        String owner = chair.getOwner();
        if (!owner.isEmpty() && !owner.equals(
            player.getUniqueID()
                .toString())) {
            return null;
        }
        if (chair.getDistanceSqToEntity(player) > 64.0D) {
            return null;
        }
        if (!GeneralConfig.chairChangeModel && !player.capabilities.isCreativeMode) {
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.change_model.disabled"));
            return null;
        }
        chair.setModelId(message.getModelId());
        return null;
    }
}
