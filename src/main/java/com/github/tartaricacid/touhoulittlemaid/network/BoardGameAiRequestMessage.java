package com.github.tartaricacid.touhoulittlemaid.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

public class BoardGameAiRequestMessage implements IMessage {

    public byte game;
    public int x;
    public int y;
    public int z;
    public int gomokuWinCount;
    public String position = "";

    public BoardGameAiRequestMessage() {}

    public BoardGameAiRequestMessage(byte game, int x, int y, int z, int gomokuWinCount, String position) {
        this.game = game;
        this.x = x;
        this.y = y;
        this.z = z;
        this.gomokuWinCount = gomokuWinCount;
        this.position = position;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        game = buf.readByte();
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        gomokuWinCount = buf.readInt();
        position = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(game);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(gomokuWinCount);
        ByteBufUtils.writeUTF8String(buf, position);
    }
}
