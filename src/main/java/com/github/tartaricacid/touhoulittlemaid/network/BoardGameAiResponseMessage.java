package com.github.tartaricacid.touhoulittlemaid.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

public class BoardGameAiResponseMessage implements IMessage {

    public byte game;
    public int x;
    public int y;
    public int z;
    public String position = "";
    public int move;
    public int pointX;
    public int pointY;
    public int pointType;
    public boolean maidLost;
    public boolean playerLost;

    public BoardGameAiResponseMessage() {}

    public BoardGameAiResponseMessage(byte game, int x, int y, int z, String position, int move, int pointX, int pointY,
        int pointType, boolean maidLost, boolean playerLost) {
        this.game = game;
        this.x = x;
        this.y = y;
        this.z = z;
        this.position = position;
        this.move = move;
        this.pointX = pointX;
        this.pointY = pointY;
        this.pointType = pointType;
        this.maidLost = maidLost;
        this.playerLost = playerLost;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        game = buf.readByte();
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        position = ByteBufUtils.readUTF8String(buf);
        move = buf.readInt();
        pointX = buf.readInt();
        pointY = buf.readInt();
        pointType = buf.readInt();
        maidLost = buf.readBoolean();
        playerLost = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(game);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeUTF8String(buf, position);
        buf.writeInt(move);
        buf.writeInt(pointX);
        buf.writeInt(pointY);
        buf.writeInt(pointType);
        buf.writeBoolean(maidLost);
        buf.writeBoolean(playerLost);
    }
}
