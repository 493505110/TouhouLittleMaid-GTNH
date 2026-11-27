package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.WirelessIOContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// PORT: upstream network/message/WirelessIOSlotConfigMessage. Apply the confirmed draft to the open Forge window.
public final class WirelessIOSlotConfigMessage implements IMessage {

    private int windowId;
    private long disabledSlots;

    public WirelessIOSlotConfigMessage() {}

    public WirelessIOSlotConfigMessage(int windowId, long disabledSlots) {
        this.windowId = windowId;
        this.disabledSlots = disabledSlots;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
        this.disabledSlots = buf.readLong();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        buf.writeLong(this.disabledSlots);
    }

    private void apply(EntityPlayerMP player) {
        if (!player.isEntityAlive() || !(player.openContainer instanceof WirelessIOContainer container)
            || container.windowId != this.windowId
            || !container.canInteractWith(player)) {
            return;
        }
        ItemWirelessIO.setSlotConfig(container.getWirelessIO(), this.disabledSlots);
        player.inventory.markDirty();
        container.detectAndSendChanges();
    }

    public static class Handler implements IMessageHandler<WirelessIOSlotConfigMessage, IMessage> {

        @Override
        public IMessage onMessage(WirelessIOSlotConfigMessage message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            if (player != null && message.disabledSlots >>> MaidInventory.BACKPACK_SLOTS == 0) {
                ServerTasks.submit(() -> message.apply(player));
            }
            return null;
        }
    }
}
