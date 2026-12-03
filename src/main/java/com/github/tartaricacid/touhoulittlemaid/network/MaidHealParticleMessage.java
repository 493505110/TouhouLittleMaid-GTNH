package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// MIT. PORT: upstream network/message/SpawnParticleMessage — breathing HEAL uses a client-side delay.
public final class MaidHealParticleMessage implements IMessage {

    private int entityId;
    private int delayTicks;

    public MaidHealParticleMessage() {}

    public MaidHealParticleMessage(int entityId, int delayTicks) {
        this.entityId = entityId;
        this.delayTicks = delayTicks;
    }

    public int getEntityId() {
        return entityId;
    }

    public int getDelayTicks() {
        return delayTicks;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        entityId = buffer.readInt();
        delayTicks = buffer.readInt();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(entityId);
        buffer.writeInt(delayTicks);
    }

    // PORT: upstream NetworkHandler#sendToNearby(Entity, Object) selects current chunk subscribers.
    public static void sendToNearby(EntityMaid maid, int delayTicks) {
        if (!(maid.worldObj instanceof WorldServer world)) {
            return;
        }
        int x = MathHelper.floor_double(maid.posX);
        int y = MathHelper.floor_double(maid.posY);
        int z = MathHelper.floor_double(maid.posZ);
        ChunkCoordIntPair chunk = new ChunkCoordIntPair(x >> 4, z >> 4);
        MaidHealParticleMessage message = new MaidHealParticleMessage(maid.getEntityId(), delayTicks);
        for (Object entry : world.playerEntities) {
            if (entry instanceof EntityPlayerMP player && player.getDistanceSq(x, y, z) < 192 * 192) {
                // 1.7.10's watcher query excludes subscribers still awaiting their initial chunk packet.
                if (world.getPlayerManager()
                    .isPlayerWatchingChunk(player, chunk.chunkXPos, chunk.chunkZPos)
                    || player.loadedChunks.contains(chunk)) {
                    CommonProxy.NETWORK.sendTo(message, player);
                }
            }
        }
    }

    public static class Handler implements IMessageHandler<MaidHealParticleMessage, IMessage> {

        @Override
        public IMessage onMessage(MaidHealParticleMessage message, MessageContext context) {
            if (context.side.isClient()) {
                TouhouLittleMaid.PROXY.showMaidHealParticles(message.entityId, message.delayTicks);
            }
            return null;
        }
    }
}
