package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** PORT: upstream network/message/SyncBaubleMessage — send a bounded display snapshot through SimpleImpl. */
public class MaidBaubleMessage implements IMessage {

    public int entityId;
    public final ItemStack[] stacks;

    public MaidBaubleMessage() {
        this.stacks = new ItemStack[BaubleInventory.SIZE];
    }

    public MaidBaubleMessage(int entityId, ItemStack[] stacks) {
        this.entityId = entityId;
        this.stacks = stacks.clone();
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.entityId = buffer.readInt();
        for (int slot = 0; slot < this.stacks.length; slot++) {
            this.stacks[slot] = ByteBufUtils.readItemStack(buffer);
        }
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.entityId);
        for (ItemStack stack : this.stacks) {
            ByteBufUtils.writeItemStack(buffer, stack);
        }
    }

    public static class Handler implements IMessageHandler<MaidBaubleMessage, IMessage> {

        @Override
        public IMessage onMessage(MaidBaubleMessage message, MessageContext context) {
            if (context.side.isClient()) {
                TouhouLittleMaid.PROXY.applyMaidBaubles(message);
            }
            return null;
        }
    }
}
