package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;

import com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position;
import com.github.tartaricacid.touhoulittlemaid.util.WChessUtil;

/**
 * PORT: upstream {@code TileEntityWChess}. Same shape as {@code TileEntityCChess}
 * with the western-chess FEN and draw rules.
 */
public class TileEntityWChess extends TileEntityBoard {

    private static final String CHESS_DATA = "ChessData";
    private static final String CHESS_COUNTER = "ChessCounter";
    private static final String SELECT_CHESS_POINT = "SelectChessPoint";
    private static final String CHECKMATE = "Checkmate";
    private static final String STALEMATE = "Stalemate";
    private static final String REPEAT = "Repeat";
    private static final String MOVE_NUMBER_LIMIT = "MoveNumberLimit";

    private Position chessData = new Position();
    private int chessCounter;
    private int selectChessPoint;
    private boolean checkmate;
    private boolean stalemate;
    private boolean repeat;
    private boolean moveNumberLimit;

    public TileEntityWChess() {
        this.chessData.fromFen(WChessUtil.INIT);
    }

    public void setEndgame(Position endgame) {
        reset();
        this.chessData = endgame;
        markDirty();
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        writeBoard(compound);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        readBoard(compound);
    }

    private void writeBoard(NBTTagCompound compound) {
        writeFacing(compound);
        compound.setString(CHESS_DATA, this.chessData.toFen());
        compound.setInteger(CHESS_COUNTER, this.chessCounter);
        compound.setInteger(SELECT_CHESS_POINT, this.selectChessPoint);
        compound.setBoolean(CHECKMATE, this.checkmate);
        compound.setBoolean(STALEMATE, this.stalemate);
        compound.setBoolean(REPEAT, this.repeat);
        compound.setBoolean(MOVE_NUMBER_LIMIT, this.moveNumberLimit);
    }

    private void readBoard(NBTTagCompound compound) {
        readFacing(compound);
        this.chessCounter = compound.getInteger(CHESS_COUNTER);
        this.selectChessPoint = compound.getInteger(SELECT_CHESS_POINT);
        if (compound.hasKey(CHESS_DATA)) {
            this.chessData.fromFen(compound.getString(CHESS_DATA));
        }
        this.checkmate = compound.getBoolean(CHECKMATE);
        this.stalemate = compound.getBoolean(STALEMATE);
        // Older boards saved stalemate as checkmate.
        if (!compound.hasKey(STALEMATE) && this.checkmate && !this.chessData.inCheck()) {
            this.checkmate = false;
            this.stalemate = true;
        }
        this.repeat = compound.getBoolean(REPEAT);
        this.moveNumberLimit = compound.getBoolean(MOVE_NUMBER_LIMIT);
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound compound = new NBTTagCompound();
        writeBoard(compound);
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 1, compound);
    }

    @Override
    public void onDataPacket(net.minecraft.network.NetworkManager net, S35PacketUpdateTileEntity packet) {
        readBoard(packet.func_148857_g());
    }

    @Override
    public void syncToClients() {
        if (this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        NBTTagCompound compound = new NBTTagCompound();
        writeBoard(compound);
        S35PacketUpdateTileEntity packet = new S35PacketUpdateTileEntity(
            this.xCoord,
            this.yCoord,
            this.zCoord,
            1,
            compound);
        for (Object obj : this.worldObj.playerEntities) {
            if (obj instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) obj;
                if (player.playerNetServerHandler != null) {
                    player.playerNetServerHandler.sendPacket(packet);
                }
            }
        }
        markDirty();
    }

    public void reset() {
        this.chessCounter = 0;
        this.selectChessPoint = 0;
        this.chessData.fromFen(WChessUtil.INIT);
        this.checkmate = false;
        this.stalemate = false;
        this.repeat = false;
        this.moveNumberLimit = false;
    }

    public Position getChessData() {
        return this.chessData;
    }

    public boolean isCheckmate() {
        return this.checkmate;
    }

    public void setCheckmate(boolean checkmate) {
        this.checkmate = checkmate;
    }

    public boolean isStalemate() {
        return this.stalemate;
    }

    public void setStalemate(boolean stalemate) {
        this.stalemate = stalemate;
    }

    public boolean isPlayerTurn() {
        return WChessUtil.isPlayer(this.chessData);
    }

    public int getChessCounter() {
        return this.chessCounter;
    }

    public void addChessCounter() {
        this.chessCounter += 1;
    }

    public int getSelectChessPoint() {
        return this.selectChessPoint;
    }

    public void setSelectChessPoint(int selectChessPoint) {
        this.selectChessPoint = selectChessPoint;
    }

    public boolean isRepeat() {
        return this.repeat;
    }

    public void setRepeat(boolean repeat) {
        this.repeat = repeat;
    }

    public boolean isMoveNumberLimit() {
        return this.moveNumberLimit;
    }

    public void setMoveNumberLimit(boolean moveNumberLimit) {
        this.moveNumberLimit = moveNumberLimit;
    }
}
