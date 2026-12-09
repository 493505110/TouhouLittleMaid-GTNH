package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.regex.Pattern;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

/**
 * PORT: upstream {@code network/message/ChairModelMessage} allows nearby players
 * to configure chairs; model changes follow the server setting and creative bypass.
 */
public class ChairModelMessageHandler implements IMessageHandler<ChairModelMessage, IMessage> {

    private static final Pattern MODEL_ID = Pattern.compile("[a-z0-9_.-]+(:[a-z0-9_./-]+)?");

    @Override
    public IMessage onMessage(ChairModelMessage message, MessageContext ctx) {
        EntityPlayerMP player = ctx.getServerHandler().playerEntity;
        if (player != null && MODEL_ID.matcher(message.getModelId())
            .matches()) {
            ServerTasks.submit(() -> apply(message, player));
        }
        return null;
    }

    private static void apply(ChairModelMessage message, EntityPlayerMP player) {
        Entity entity = player.worldObj.getEntityByID(message.getEntityId());
        if (!(entity instanceof EntityChair chair) || !chair.isEntityAlive()
            || chair.getDistanceSqToEntity(player) > 64.0D) {
            return;
        }
        if (!GeneralConfig.chairChangeModel && !player.capabilities.isCreativeMode) {
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.change_model.disabled"));
            return;
        }
        if (message.getSettings() == null) {
            chair.setModelId(message.getModelId());
        } else {
            chair.applyModelData(message.getSettings());
        }
        MaidAchievements.CHANGE_CHAIR_MODEL.award(player);
    }
}
