package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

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
        Entity entity = player.worldObj.getEntityByID(message.entityId);
        if (!(entity instanceof EntityMaid)) {
            return null;
        }
        EntityMaid maid = (EntityMaid) entity;
        if (!maid.isEntityAlive() || !maid.isOwnedBy(player) || player.getDistanceSqToEntity(maid) > 64.0D) {
            return null;
        }
        // The model list is client-side (custom packs live in the client's
        // game directory), so only reject malformed ids here. Upstream uses a
        // server-side model table for the same check.
        if (message.skinId == null || message.skinId.isEmpty()
            || message.skinId.length() > 128
            || !message.skinId.matches("[a-z0-9_.-]+(:[a-z0-9_./-]+)?")) {
            return null;
        }
        maid.setSkinId(message.skinId);
        return null;
    }
}
