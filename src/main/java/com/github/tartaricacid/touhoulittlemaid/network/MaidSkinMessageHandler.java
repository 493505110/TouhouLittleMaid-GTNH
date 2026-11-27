package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public class MaidSkinMessageHandler implements IMessageHandler<MaidSkinMessage, IMessage> {

    @Override
    public IMessage onMessage(MaidSkinMessage message, MessageContext context) {
        EntityPlayerMP player = context.getServerHandler().playerEntity;
        if (player == null) {
            return null;
        }
        ServerTasks.submit(() -> apply(message, player));
        return null;
    }

    private static void apply(MaidSkinMessage message, EntityPlayerMP player) {
        if (player.isDead || !player.worldObj.playerEntities.contains(player)) {
            return;
        }
        Entity entity = player.worldObj.getEntityByID(message.entityId);
        if (!(entity instanceof EntityMaid maid) || !maid.isEntityAlive()
            || !maid.isOwnedBy(player)
            || player.getDistanceSqToEntity(maid) > 64.0D) {
            return;
        }
        if (!GeneralConfig.maidChangeModel && !player.capabilities.isCreativeMode) {
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.change_model.disabled"));
            return;
        }
        // The model list is client-side (custom packs live in the client's
        // game directory), so only reject malformed ids here. Upstream uses a
        // server-side model table for the same check.
        if (message.skinId == null || message.skinId.isEmpty()
            || message.skinId.length() > 128
            || !message.skinId.matches("[a-z0-9_.-]+(:[a-z0-9_./-]+)?")) {
            return;
        }
        maid.setSkinId(message.skinId);
        MaidAchievements.CHANGE_MAID_MODEL.award(player);
    }
}
