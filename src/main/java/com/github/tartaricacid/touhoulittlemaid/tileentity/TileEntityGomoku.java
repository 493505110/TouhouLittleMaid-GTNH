package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.GomokuCodec;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Point;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Statue;

/**
 * PORT: upstream {@code TileEntityGomoku}. The 15x15 board is stored as a
 * list of int arrays. 1.7.10 needs an explicit {@code S35} broadcast after a
 * move so nearby clients can redraw the pieces.
 */
public class TileEntityGomoku extends TileEntityBoard {

    private static final String CHESS_DATA = "ChessData";
    private static final String STATUE_TAG = "Statue";
    private static final String PLAYER_TURN = "PlayerTurn";
    private static final String CHESS_COUNTER = "ChessCounter";
    private static final String LATEST_CHESS_POINT = "LatestChessPoint";

    @Override
    protected int placementFacing(int yawQuarterTurns) {
        return -yawQuarterTurns;
    }

    @Override
    protected double maidSeatDistance() {
        return 1.5D;
    }

    @Override
    protected int maidSeatSide() {
        return getFacing();
    }

    private int[][] chessData = new int[15][15];
    private int statue = Statue.IN_PROGRESS.ordinal();
    private boolean playerTurn = true;
    private int chessCounter;
    private Point latestChessPoint = Point.NULL;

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
        compound.setBoolean("WorldAxes", true);
        NBTTagList list = new NBTTagList();
        for (int[] row : this.chessData) {
            list.appendTag(new NBTTagIntArray(row));
        }
        compound.setTag(CHESS_DATA, list);
        compound.setInteger(STATUE_TAG, this.statue);
        compound.setBoolean(PLAYER_TURN, this.playerTurn);
        compound.setInteger(CHESS_COUNTER, this.chessCounter);
        compound.setTag(LATEST_CHESS_POINT, Point.toTag(this.latestChessPoint));
    }

    private void readBoard(NBTTagCompound compound) {
        readFacing(compound);
        NBTTagList list = compound.getTagList(CHESS_DATA, 11);
        this.chessData = new int[15][15];
        for (int i = 0; i < list.tagCount() && i < 15; i++) {
            int[] row = list.func_150306_c(i);
            if (row != null && row.length == 15) {
                this.chessData[i] = row;
            }
        }
        this.statue = compound.hasKey(STATUE_TAG) ? compound.getInteger(STATUE_TAG) : 0;
        this.playerTurn = compound.getBoolean(PLAYER_TURN);
        this.chessCounter = compound.getInteger(CHESS_COUNTER);
        this.latestChessPoint = compound.hasKey(LATEST_CHESS_POINT)
            ? Point.fromTag(compound.getCompoundTag(LATEST_CHESS_POINT))
            : Point.NULL;
        // Older saves stored model-local points. Preserve world positions, including the last move.
        if (!compound.getBoolean("WorldAxes")) {
            for (int turn = 0; turn < getFacing(); turn++) {
                int[][] rotated = new int[15][15];
                for (int x = 0; x < 15; x++) {
                    for (int z = 0; z < 15; z++) rotated[14 - z][x] = chessData[x][z];
                }
                chessData = rotated;
                Point last = latestChessPoint;
                if (!Point.NULL.equals(last)) latestChessPoint = new Point(14 - last.y, last.x, last.type);
            }
        }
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

    /** Sends the current board to every player in this dimension. */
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
        this.chessData = new int[15][15];
        this.statue = Statue.IN_PROGRESS.ordinal();
        this.playerTurn = true;
        this.chessCounter = 0;
        this.latestChessPoint = Point.NULL;
    }

    public void clickWithDebug() {
        int[][] drawBoard = new int[15][15];
        for (int x = 0; x < 15; x++) {
            boolean blackFirst = (x / 2) % 2 == 0;
            for (int y = 0; y < 15; y++) {
                if (x == 14 && 12 <= y) {
                    drawBoard[x][y] = Point.EMPTY;
                    continue;
                }
                if (blackFirst) {
                    drawBoard[x][y] = (y % 2 == 0) ? Point.BLACK : Point.WHITE;
                } else {
                    drawBoard[x][y] = (y % 2 == 0) ? Point.WHITE : Point.BLACK;
                }
            }
        }
        this.chessData = drawBoard;
        this.latestChessPoint = new Point(14, 10, Point.WHITE);
        this.chessCounter = 15 * 15 - 3;
        this.statue = Statue.IN_PROGRESS.ordinal();
        this.playerTurn = true;
    }

    public int[][] getChessData() {
        return this.chessData;
    }

    public void setChessData(int x, int y, int type) {
        this.chessData[x][y] = type;
        this.latestChessPoint = new Point(x, y, type);
        this.chessCounter += 1;
    }

    public boolean isPlayerTurn() {
        return this.playerTurn;
    }

    public void setPlayerTurn(boolean playerTurn) {
        this.playerTurn = playerTurn;
    }

    public void setStatue(Statue statue) {
        this.statue = statue.ordinal();
    }

    public Statue getStatue() {
        return Statue.values()[MathHelper.clamp_int(this.statue, 0, Statue.values().length - 1)];
    }

    public int getChessCounter() {
        return this.chessCounter;
    }

    public Point getLatestChessPoint() {
        return this.latestChessPoint;
    }

    public GomokuCodec.StateData getStateData() {
        return new GomokuCodec.StateData(this.chessData, this.chessCounter, this.latestChessPoint);
    }

    public void setStateData(GomokuCodec.StateData stateData) {
        reset();
        this.chessData = stateData.board();
        this.chessCounter = stateData.turnCount();
        this.latestChessPoint = stateData.latestPoint();
        markDirty();
    }
}
