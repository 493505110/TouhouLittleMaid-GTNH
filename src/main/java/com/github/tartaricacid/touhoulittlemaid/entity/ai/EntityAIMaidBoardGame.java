package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard;

// PORT: upstream entity/ai/brain/task/MaidBoardGameTask — walk to a free board before sitting.
public class EntityAIMaidBoardGame extends EntityAIBase {

    private static final int SCAN_INTERVAL = 10;
    private final EntityMaid maid;
    private TileEntityBoard target;
    private int nextScanTick;
    private int targetTicks;
    private boolean finished;

    public EntityAIMaidBoardGame(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        // PORT: MaidCheckRateTask skips N entity ticks, not N polls of the 1.7.10 goal selector.
        if (maid.ticksExisted - nextScanTick < 0) return false;
        nextScanTick = maid.ticksExisted + 1
            + SCAN_INTERVAL
            + maid.getRNG()
                .nextInt(SCAN_INTERVAL);
        if (!maid.isTamed() || maid.ridingEntity != null || maid.isSitting()) return false;
        ChunkCoordinates origin = new ChunkCoordinates(
            MathHelper.floor_double(maid.posX),
            MathHelper.floor_double(maid.posY),
            MathHelper.floor_double(maid.posZ));
        ChunkCoordinates center = maid.hasHome() ? maid.getHomePosition() : origin;
        int radius = (int) maid.getTask()
            .searchRadius(maid);
        double distance = Double.POSITIVE_INFINITY;
        target = null;
        for (Object entry : new ArrayList<>(maid.worldObj.loadedTileEntityList)) {
            if (!(entry instanceof TileEntityBoard board) || board.isInvalid()
                || center.getDistanceSquared(board.xCoord, board.yCoord, board.zCoord) > radius * radius
                || !maid.isWithinHomeDistance(board.xCoord, board.yCoord, board.zCoord)
                || EntitySit.hasSeat(maid.worldObj, board.xCoord, board.yCoord, board.zCoord, EntitySit.BOARD_GAME)) {
                continue;
            }
            Vec3 seat = board.getSeatClearanceCell();
            double nextDistance = origin.getDistanceSquared(board.xCoord, board.yCoord, board.zCoord);
            if (nextDistance < distance
                && maid.isWithinHomeDistance(
                    MathHelper.floor_double(seat.xCoord),
                    MathHelper.floor_double(seat.yCoord),
                    MathHelper.floor_double(seat.zCoord))
                && (board.canReachBoard(maid) || pathToBoard(board) != null)) {
                target = board;
                distance = nextDistance;
            }
        }
        if (target != null && !target.canReachBoard(maid)) {
            nextScanTick = maid.ticksExisted + 6;
        }
        finished = false;
        targetTicks = 0;
        return target != null;
    }

    @Override
    public boolean continueExecuting() {
        return !finished && target != null
            && !target.isInvalid()
            && maid.ridingEntity == null
            && ++targetTicks < 300
            && maid.isWithinHomeDistance(target.xCoord, target.yCoord, target.zCoord)
            && !EntitySit.hasSeat(maid.worldObj, target.xCoord, target.yCoord, target.zCoord, EntitySit.BOARD_GAME);
    }

    @Override
    public void updateTask() {
        maid.getLookHelper()
            .setLookPosition(
                target.xCoord + 0.5D,
                target.yCoord + 0.5D,
                target.zCoord + 0.5D,
                10.0F,
                maid.getVerticalFaceSpeed());
        if (target.canReachBoard(maid)) {
            finished = true;
            target.trySeatMaid(maid);
        } else if (maid.getNavigator()
            .noPath()) {
                PathEntity path = pathToBoard(target);
                if (path == null || !maid.getNavigator()
                    .setPath(path, EntityMaid.TASK_SPEED)) {
                    finished = true;
                }
            }
    }

    private PathEntity pathToBoard(TileEntityBoard board) {
        PathEntity path = maid.getNavigator()
            .getPathToXYZ(board.xCoord + 0.5D, board.yCoord, board.zCoord + 0.5D);
        if (path == null || path.isFinished()) return null;
        PathPoint end = path.getFinalPathPoint();
        if (end == null) return null;
        double dx = end.xCoord - board.xCoord;
        double dy = end.yCoord - board.yCoord - 0.5D;
        double dz = end.zCoord - board.zCoord;
        return dx * dx + dy * dy + dz * dz < 4.0D ? path : null;
    }

    @Override
    public void resetTask() {
        target = null;
        maid.getNavigator()
            .clearPathEntity();
    }
}
