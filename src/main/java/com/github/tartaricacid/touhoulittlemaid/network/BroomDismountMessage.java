package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// PORT: upstream network/message/DismountMessage — the broom-only action needs no payload in 1.7.10.
public final class BroomDismountMessage implements IMessage {

    public BroomDismountMessage() {}

    @Override
    public void fromBytes(ByteBuf buf) {}

    @Override
    public void toBytes(ByteBuf buf) {}

    public static class Handler implements IMessageHandler<BroomDismountMessage, IMessage> {

        @Override
        public IMessage onMessage(BroomDismountMessage message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ServerTasks.submit(() -> dismountBroom(player));
            return null;
        }

        private static void dismountBroom(EntityPlayerMP player) {
            if (player.isEntityAlive() && player.ridingEntity instanceof EntityBroom broom
                && !broom.isDead
                && broom.riddenByEntity == player) {
                player.mountEntity(null);
            }
        }
    }
}
