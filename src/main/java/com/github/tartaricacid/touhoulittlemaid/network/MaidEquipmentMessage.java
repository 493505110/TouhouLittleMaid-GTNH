package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * Synchronises the six equipment slots to the client. 1.7.10 only syncs the
 * maid inventory through container slots while the GUI is open, so animation
 * overlays (held item, armor, ...) need this push.
 */
public class MaidEquipmentMessage implements IMessage {

    public int entityId;
    public final ItemStack[] stacks = new ItemStack[MaidInventory.EQUIPMENT_SLOTS];

    public MaidEquipmentMessage() {}

    public static MaidEquipmentMessage of(EntityMaid maid) {
        MaidEquipmentMessage message = new MaidEquipmentMessage();
        message.entityId = maid.getEntityId();
        for (int slot = 0; slot < MaidInventory.EQUIPMENT_SLOTS; slot++) {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            message.stacks[slot] = stack == null ? null : stack.copy();
        }
        return message;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.entityId = buf.readInt();
        // SimpleNetworkWrapper hands us a plain ByteBuf, not PacketBuffer;
        // ByteBufUtils is the 1.7.10 equivalent of the packet helpers.
        for (int slot = 0; slot < MaidInventory.EQUIPMENT_SLOTS; slot++) {
            this.stacks[slot] = ByteBufUtils.readItemStack(buf);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.entityId);
        for (int slot = 0; slot < MaidInventory.EQUIPMENT_SLOTS; slot++) {
            ByteBufUtils.writeItemStack(buf, this.stacks[slot]);
        }
    }

    /** A newly tracking player also needs equipment that has not changed recently. */
    public static class Tracker {

        @SubscribeEvent
        public void onStartTracking(PlayerEvent.StartTracking event) {
            if (event.target instanceof EntityMaid maid && event.entityPlayer instanceof EntityPlayerMP player) {
                CommonProxy.NETWORK.sendTo(MaidEquipmentMessage.of(maid), player);
                maid.getBaubleInventory()
                    .sendDisplayTo(player);
            }
        }
    }
}
