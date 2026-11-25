package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// PORT: upstream EntityBroom#openCustomInventoryScreen — send the request without vanilla's passenger hook.
public final class BroomInventoryMessage implements IMessage {

    private int broomId = -1;

    public BroomInventoryMessage() {}

    public BroomInventoryMessage(int broomId) {
        this.broomId = broomId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() == Integer.BYTES) {
            broomId = buf.readInt();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(broomId);
    }

    public static class Handler implements IMessageHandler<BroomInventoryMessage, IMessage> {

        @Override
        public IMessage onMessage(BroomInventoryMessage message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ServerTasks.submit(() -> openInventory(player, message.broomId));
            return null;
        }

        private static void openInventory(EntityPlayerMP player, int broomId) {
            if (!player.isEntityAlive() || player.openContainer != player.inventoryContainer
                || !(player.ridingEntity instanceof EntityBroom broom)
                || broom.isDead
                || broom.riddenByEntity != player
                || broom.getEntityId() != broomId) {
                return;
            }
            EntityMaid maid = broom.getMaidPassenger();
            if (maid != null && maid.isOwnedBy(player)) {
                maid.openMaidGui(player);
            } else {
                CommonProxy.NETWORK.sendTo(new OpenBroomRiderInventoryMessage(broomId), player);
            }
        }
    }
}
