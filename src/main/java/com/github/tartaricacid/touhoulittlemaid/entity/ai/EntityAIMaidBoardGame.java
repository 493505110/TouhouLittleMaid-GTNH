package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard;

// PORT: upstream entity/ai/brain/task/MaidBoardGameTask — walk to a free board before sitting.
public class EntityAIMaidBoardGame extends EntityAIBase {

    private final EntityMaid maid;
    private TileEntityBoard target;
    private int cooldown;
    private int targetTicks;
    private boolean finished;

    public EntityAIMaidBoardGame(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--cooldown > 0 || !maid.isTamed() || maid.ridingEntity != null || maid.isSitting()) {
            return false;
        }
        cooldown = 20;
        ChunkCoordinates center = maid.hasHome() ? maid.getHomePosition()
            : new ChunkCoordinates(
                MathHelper.floor_double(maid.posX),
                MathHelper.floor_double(maid.posY),
                MathHelper.floor_double(maid.posZ));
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
            Vec3 seat = board.getMaidSeatPosition();
            double nextDistance = maid.getDistanceSq(seat.xCoord, seat.yCoord, seat.zCoord);
            if (nextDistance < distance && (nextDistance <= 4 || maid.getNavigator()
                .getPathToXYZ(seat.xCoord, seat.yCoord, seat.zCoord) != null)) {
                target = board;
                distance = nextDistance;
            }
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
        Vec3 seat = target.getMaidSeatPosition();
        maid.getLookHelper()
            .setLookPosition(
                target.xCoord + 0.5D,
                target.yCoord + 0.5D,
                target.zCoord + 0.5D,
                10.0F,
                maid.getVerticalFaceSpeed());
        if (maid.getDistanceSq(seat.xCoord, seat.yCoord, seat.zCoord) <= 4.0D) {
            finished = target.trySeatMaid(maid);
        } else if (maid.getNavigator()
            .noPath()) {
                maid.getNavigator()
                    .tryMoveToXYZ(seat.xCoord, seat.yCoord, seat.zCoord, EntityMaid.TASK_SPEED);
            }
    }

    @Override
    public void resetTask() {
        target = null;
        maid.getNavigator()
            .clearPathEntity();
    }
}
