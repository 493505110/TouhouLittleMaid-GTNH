package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import static com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain.HOME_SCHEDULE_WALK;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream SchedulePos#tick uses Brain walk memories; 1.7.10 uses a priority movement task.
public class EntityAIMaidReturnHome extends EntityAIBase {

    private static final int REPATH_INTERVAL = 20;
    private static final int SCHEDULE_REACH = 3;
    private static final double SCHEDULE_SPEED = 1.4D;

    private final EntityMaid maid;
    private int repath;
    private MaidActivity schedulePhase;
    private MaidActivity attemptedPhase;
    private int nextScheduleAttempt;
    private PathEntity schedulePath;

    public EntityAIMaidReturnHome(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (!canReturn()) {
            return false;
        }
        if (!maid.isWithinHomeDistanceCurrentPosition()) {
            return true;
        }
        MaidActivity phase = pendingPhase();
        if (phase == null || (phase == attemptedPhase && maid.ticksExisted - nextScheduleAttempt < 0)) {
            return false;
        }
        attemptedPhase = phase;
        nextScheduleAttempt = maid.ticksExisted + REPATH_INTERVAL;
        ChunkCoordinates center = maid.getHomePosition();
        if (!maid.worldObj.blockExists(center.posX, center.posY, center.posZ)) {
            return false;
        }
        PathEntity path = maid.getNavigator()
            .getPathToXYZ(center.posX + 0.5D, center.posY, center.posZ + 0.5D);
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        if (end == null || !withinScheduleReach(center, end.xCoord, end.yCoord, end.zCoord)
            || !maid.isWithinHomeDistance(end.xCoord, end.yCoord, end.zCoord)) {
            return false;
        }
        schedulePhase = phase;
        schedulePath = path;
        return true;
    }

    private boolean canReturn() {
        return maid.isTamed() && maid.isHomeMode()
            && maid.hasHome()
            && !maid.isSitting()
            && maid.ridingEntity == null
            && !maid.isSleeping()
            && !maid.getLeashed()
            && !maid.isPanicActive()
            && maid.getBrain()
                .getActivity() != MaidActivity.PANIC;
    }

    private MaidActivity pendingPhase() {
        MaidActivity phase = maid.getBrain()
            .getMemory(HOME_SCHEDULE_WALK)
            .orElse(null);
        if (phase != null && withinScheduleReach(
            maid.getHomePosition(),
            MathHelper.floor_double(maid.posX),
            MathHelper.floor_double(maid.posY),
            MathHelper.floor_double(maid.posZ))) {
            maid.getBrain()
                .eraseMemory(HOME_SCHEDULE_WALK);
            return null;
        }
        return phase;
    }

    private static boolean withinScheduleReach(ChunkCoordinates center, int x, int y, int z) {
        return Math.abs(center.posX - x) + Math.abs(center.posY - y) + Math.abs(center.posZ - z) <= SCHEDULE_REACH;
    }

    @Override
    public boolean continueExecuting() {
        if (!canReturn()) {
            return false;
        }
        boolean outside = !maid.isWithinHomeDistanceCurrentPosition();
        if (schedulePhase == null) {
            return outside;
        }
        return !outside && pendingPhase() == schedulePhase
            && !maid.getNavigator()
                .noPath();
    }

    @Override
    public void startExecuting() {
        repath = 0;
        if (schedulePath != null) {
            maid.getNavigator()
                .setPath(schedulePath, SCHEDULE_SPEED);
            schedulePath = null;
        }
    }

    @Override
    public void updateTask() {
        var center = maid.getHomePosition();
        if (schedulePhase != null) {
            maid.getLookHelper()
                .setLookPosition(
                    center.posX + 0.5D,
                    center.posY + 0.5D,
                    center.posZ + 0.5D,
                    10.0F,
                    maid.getVerticalFaceSpeed());
            return;
        }
        if (--repath > 0) {
            return;
        }
        repath = REPATH_INTERVAL;
        double threshold = maid.func_110174_bM() + 4;
        PathEntity path = maid.getNavigator()
            .getPath();
        PathPoint end = path == null || path.isFinished() ? null : path.getFinalPathPoint();
        if (end != null && end.xCoord == center.posX && end.yCoord == center.posY && end.zCoord == center.posZ) {
            return;
        }
        if (maid.homeDistanceSq(center.posX, center.posY, center.posZ) > threshold * threshold
            && maid.teleportToHome()) {
            return;
        }
        maid.getNavigator()
            .tryMoveToXYZ(center.posX + 0.5D, center.posY, center.posZ + 0.5D, SCHEDULE_SPEED);
    }

    @Override
    public void resetTask() {
        schedulePhase = null;
        maid.getNavigator()
            .clearPathEntity();
    }
}
