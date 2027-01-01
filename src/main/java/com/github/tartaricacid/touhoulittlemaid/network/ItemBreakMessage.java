package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// PORT: upstream network/message/ItemBreakMessage — 1.7.10 plays the item crack effect on clients.
public final class ItemBreakMessage implements IMessage {

    private int entityId = -1;
    private ItemStack stack;

    public ItemBreakMessage() {}

    public ItemBreakMessage(int entityId, ItemStack stack) {
        this.entityId = entityId;
        this.stack = stack == null ? null : stack.copy();
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        entityId = buffer.readInt();
        stack = ByteBufUtils.readItemStack(buffer);
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(entityId);
        ByteBufUtils.writeItemStack(buffer, stack);
    }

    public static class Handler implements IMessageHandler<ItemBreakMessage, IMessage> {

        @Override
        public IMessage onMessage(ItemBreakMessage message, MessageContext context) {
            if (context.side.isClient() && message.entityId >= 0 && message.stack != null) {
                TouhouLittleMaid.PROXY.showItemBreak(message.entityId, message.stack);
            }
            return null;
        }
    }
}
