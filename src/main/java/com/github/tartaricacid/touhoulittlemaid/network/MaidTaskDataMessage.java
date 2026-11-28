package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.player.PlayerEvent;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Synchronizes a maid's registered extension data to players tracking it. */
public final class MaidTaskDataMessage implements IMessage {

    private int entityId;
    private NBTTagCompound data = new NBTTagCompound();

    public MaidTaskDataMessage() {}

    private MaidTaskDataMessage(EntityMaid maid) {
        this.entityId = maid.getEntityId();
        this.data = maid.getSyncedTaskData();
    }

    public int getEntityId() {
        return this.entityId;
    }

    public NBTTagCompound getData() {
        return this.data;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.entityId = buffer.readInt();
        NBTTagCompound decoded = ByteBufUtils.readTag(buffer);
        this.data = decoded == null ? new NBTTagCompound() : decoded;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.entityId);
        ByteBufUtils.writeTag(buffer, this.data);
    }

    public static void sendToTracking(EntityMaid maid) {
        MaidTaskDataMessage message = new MaidTaskDataMessage(maid);
        for (Object object : maid.worldObj.playerEntities) {
            if (object instanceof EntityPlayerMP player && player.getDistanceSqToEntity(maid) <= 80.0D * 80.0D) {
                CommonProxy.NETWORK.sendTo(message, player);
            }
        }
    }

    public static final class Handler implements IMessageHandler<MaidTaskDataMessage, IMessage> {

        @Override
        public IMessage onMessage(MaidTaskDataMessage message, MessageContext context) {
            if (context.side.isClient()) {
                TouhouLittleMaid.PROXY.applyMaidTaskData(message);
            }
            return null;
        }
    }

    /** A newly tracking client needs the current snapshot even without a recent mutation. */
    public static final class Tracker {

        @SubscribeEvent
        public void onStartTracking(PlayerEvent.StartTracking event) {
            if (event.target instanceof EntityMaid maid && event.entityPlayer instanceof EntityPlayerMP player) {
                CommonProxy.NETWORK.sendTo(new MaidTaskDataMessage(maid), player);
            }
        }
    }
}
