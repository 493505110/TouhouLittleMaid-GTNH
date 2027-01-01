package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// MIT. PORT: upstream network/message/SpawnParticleMessage — coordinate payload avoids entity tracking races.
public final class MaidReleaseParticleMessage implements IMessage {

    private double x;
    private double y;
    private double z;

    public MaidReleaseParticleMessage() {}

    private MaidReleaseParticleMessage(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.x = buffer.readDouble();
        this.y = buffer.readDouble();
        this.z = buffer.readDouble();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeDouble(this.x);
        buffer.writeDouble(this.y);
        buffer.writeDouble(this.z);
    }

    public static void sendToNearby(World world, double x, double y, double z) {
        if (world instanceof WorldServer) {
            WorldServer server = (WorldServer) world;
            int blockX = MathHelper.floor_double(x);
            int blockY = MathHelper.floor_double(y);
            int blockZ = MathHelper.floor_double(z);
            ChunkCoordIntPair chunk = new ChunkCoordIntPair(blockX >> 4, blockZ >> 4);
            MaidReleaseParticleMessage message = new MaidReleaseParticleMessage(x, y, z);
            for (Object entry : server.playerEntities) {
                if (entry instanceof EntityPlayerMP player && player.getDistanceSq(blockX, blockY, blockZ) < 192 * 192
                    && (server.getPlayerManager()
                        .isPlayerWatchingChunk(player, chunk.chunkXPos, chunk.chunkZPos)
                        || player.loadedChunks.contains(chunk))) {
                    CommonProxy.NETWORK.sendTo(message, player);
                }
            }
        }
    }

    public static final class Handler implements IMessageHandler<MaidReleaseParticleMessage, IMessage> {

        @Override
        public IMessage onMessage(MaidReleaseParticleMessage message, MessageContext context) {
            if (context.side.isClient()) {
                TouhouLittleMaid.PROXY.showMaidReleaseParticles(message.x, message.y, message.z);
            }
            return null;
        }
    }
}
