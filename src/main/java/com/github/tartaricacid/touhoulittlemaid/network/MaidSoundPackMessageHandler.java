package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSoundPacks;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

/** Applies a voice pack selection from the maid sound page. */
public class MaidSoundPackMessageHandler implements IMessageHandler<MaidSoundPackMessage, IMessage> {

    @Override
    public IMessage onMessage(MaidSoundPackMessage message, MessageContext context) {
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
        if (!MaidSoundPacks.exists(message.packId)) {
            return null;
        }
        maid.setSoundPackId(message.packId);
        return null;
    }
}
