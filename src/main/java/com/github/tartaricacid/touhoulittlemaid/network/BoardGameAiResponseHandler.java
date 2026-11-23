package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;

import com.github.tartaricacid.touhoulittlemaid.block.BlockCChess;
import com.github.tartaricacid.touhoulittlemaid.block.BlockGomoku;
import com.github.tartaricacid.touhoulittlemaid.block.BlockWChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public class BoardGameAiResponseHandler implements IMessageHandler<BoardGameAiResponseMessage, IMessage> {

    @Override
    public IMessage onMessage(BoardGameAiResponseMessage message, MessageContext context) {
        if (context.side.isServer()) {
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            if (player != null) {
                ServerTasks.submit(() -> applyMove(message, player));
            }
        }
        return null;
    }

    private static void applyMove(BoardGameAiResponseMessage message, EntityPlayerMP player) {
        if (!player.worldObj.blockExists(message.x, message.y, message.z)) {
            return;
        }
        TileEntity tile = player.worldObj.getTileEntity(message.x, message.y, message.z);
        if (message.game == 0 && tile instanceof TileEntityGomoku gomoku) {
            BlockGomoku.applyAiMove(gomoku, player, message);
        } else if (message.game == 1 && tile instanceof TileEntityCChess chess) {
            BlockCChess.applyAiMove(chess, player, message);
        } else if (message.game == 2 && tile instanceof TileEntityWChess chess) {
            BlockWChess.applyAiMove(chess, player, message);
        }
    }
}
