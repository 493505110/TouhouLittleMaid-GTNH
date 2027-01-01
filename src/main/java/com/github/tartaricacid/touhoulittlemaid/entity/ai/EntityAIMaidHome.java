package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.inventory.IInventory;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.block.BlockJoy;
import com.github.tartaricacid.touhoulittlemaid.block.BlockMaidBed;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;

// PORT: upstream MaidBedTask / MaidHomeMealTask — look for nearby loaded tile entities.
public class EntityAIMaidHome extends EntityAIBase {

    private static final int SEARCH_RANGE = 12;
    private static final int CHECK_INTERVAL = 5;
    private static final int MEAL_RETRY_DELAY = 200;
    private static final double HOME_ACTIVITY_SPEED = EntityMaid.TASK_SPEED;
    private static final double REACH_SQ = 2.25D;
    private static final double CENTER_REACH_SQ = 4.0D;
    private static final double PICNIC_REACH_SQ = 8.0D;
    private static final int[][] ADJACENT = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };

    private final EntityMaid maid;
    private final MaidHomeMeal meal;
    private boolean takingMeal;
    private Entity mealMount;
    private MaidActivity mealActivity;
    private TileEntity target;
    private PathEntity path;
    private MaidActivity activity;
    private int[] visitedSchedule;
    private int x;
    private int y;
    private int z;
    private double reachX;
    private double reachY;
    private double reachZ;
    private double reachSq;
    private int cooldown;
    private int nextMealAttempt;
    private boolean finished;

    public EntityAIMaidHome(EntityMaid maid) {
        this.maid = maid;
        this.meal = new MaidHomeMeal(maid);
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--cooldown > 0 || !canMove()) {
            return false;
        }
        cooldown = CHECK_INTERVAL;
        MaidActivity current = maid.getBrain()
            .getActivity();
        if (activity != current) {
            visitedSchedule = null;
            activity = current;
        }
        int[] schedule = schedulePoint();
        if (schedule == null) {
            visitedSchedule = null;
        }
        boolean schedulePending = schedule != null && !Arrays.equals(visitedSchedule, schedule);
        if (schedulePending && maid.getDistanceSq(schedule[0] + 0.5D, schedule[1] + 1.0D, schedule[2] + 0.5D)
            > SEARCH_RANGE * SEARCH_RANGE) {
            return chooseSchedule(schedule);
        }

        List<TileEntity> candidates = nearbyTiles();
        candidates.sort(
            Comparator.comparingInt(this::preference)
                .thenComparingDouble(this::candidateDistanceSq));
        for (TileEntity tile : candidates) {
            if (isSeat(tile)) {
                if (choose(tile, tile.xCoord, tile.yCoord, tile.zCoord)) {
                    return true;
                }
            } else if (tile instanceof TileEntitySnackCabinet) {
                for (int[] offset : ADJACENT) {
                    if (choose(tile, tile.xCoord + offset[0], tile.yCoord, tile.zCoord + offset[1])) {
                        return true;
                    }
                }
            } else if (tile instanceof TileEntityPicnicMat mat) {
                int[] seat = mat.findFreeSeat();
                if (seat != null && choose(tile, seat[0], tile.yCoord, seat[1])) {
                    return true;
                }
            }
        }
        return schedulePending && chooseSchedule(schedule);
    }

    // PORT: MaidBedTask and MaidJoyTask rank POIs by block position but act from the exact entity position.
    private static boolean isSeat(TileEntity tile) {
        return tile instanceof TileEntityJoy || tile instanceof TileEntityMaidBed;
    }

    private double candidateDistanceSq(TileEntity tile) {
        return isSeat(tile) ? maid.homeDistanceSq(tile.xCoord, tile.yCoord, tile.zCoord)
            : maid.getDistanceSq(tile.xCoord + 0.5D, tile.yCoord + 0.5D, tile.zCoord + 0.5D);
    }

    private boolean inReach(TileEntity tile, double x, double y, double z, double radiusSq) {
        double distance = maid.getDistanceSq(x, y, z);
        return isSeat(tile) ? distance < radiusSq : distance <= radiusSq;
    }

    private boolean canMove() {
        MaidActivity current = maid.getBrain()
            .getActivity();
        return maid.isTamed() && !maid.isSitting()
            && !maid.isUsingItem()
            && maid.ridingEntity == null
            && !maid.getLeashed()
            && current != null
            && current != MaidActivity.PANIC;
    }

    private int[] schedulePoint() {
        if (!maid.isHomeMode() || !maid.isScheduleConfigured() || maid.getScheduleDimension() != maid.dimension) {
            return null;
        }
        return switch (activity) {
            case WORK -> maid.getSchedulePoint("work");
            case IDLE -> maid.getSchedulePoint("idle");
            case REST -> maid.getSchedulePoint("rest");
            default -> null;
        };
    }

    private boolean chooseSchedule(int[] point) {
        for (int dy = 0; dy <= 1; dy++) {
            int targetY = point[1] + dy;
            if (maid.getDistanceSq(point[0] + 0.5D, targetY, point[2] + 0.5D) <= REACH_SQ) {
                visitedSchedule = point;
                return false;
            }
            if (choose(null, point[0], targetY, point[2])) {
                return true;
            }
        }
        return false;
    }

    private boolean choose(TileEntity tile, int x, int y, int z) {
        if (!maid.worldObj.blockExists(x, y, z) || !maid.isWithinHomeDistance(x, y, z)) {
            return false;
        }
        boolean picnic = tile instanceof TileEntityPicnicMat;
        boolean centerApproach = picnic || isSeat(tile);
        double goalX = centerApproach ? tile.xCoord + 0.5D : x + 0.5D;
        double goalY = isSeat(tile) ? tile.yCoord + 0.5D : picnic ? tile.yCoord : y;
        double goalZ = centerApproach ? tile.zCoord + 0.5D : z + 0.5D;
        double goalReachSq = picnic ? PICNIC_REACH_SQ : centerApproach ? CENTER_REACH_SQ : REACH_SQ;
        boolean arrived = inReach(tile, goalX, goalY, goalZ, goalReachSq);
        int pathX = centerApproach ? tile.xCoord : x;
        int pathY = centerApproach ? tile.yCoord : y;
        int pathZ = centerApproach ? tile.zCoord : z;
        PathEntity trial = arrived ? null
            : maid.getNavigator()
                .getPathToXYZ(pathX + 0.5D, pathY, pathZ + 0.5D);
        if (!arrived) {
            PathPoint end = trial == null ? null : trial.getFinalPathPoint();
            if (end == null || Math.abs(end.xCoord - pathX) > 1
                || Math.abs(end.yCoord - pathY) > 1
                || Math.abs(end.zCoord - pathZ) > 1) {
                return false;
            }
        }
        target = tile;
        path = trial;
        this.x = x;
        this.y = y;
        this.z = z;
        reachX = goalX;
        reachY = goalY;
        reachZ = goalZ;
        reachSq = goalReachSq;
        finished = false;
        return true;
    }

    private List<TileEntity> nearbyTiles() {
        World world = maid.worldObj;
        int range = maid.isHomeMode() && maid.hasHome() ? (int) maid.func_110174_bM() : GeneralConfig.maidNonHomeRange;
        int sx = maid.isHomeMode() && maid.hasHome() ? maid.getHomePosition().posX : MathHelper.floor_double(maid.posX);
        int sy = maid.isHomeMode() && maid.hasHome() ? maid.getHomePosition().posY : MathHelper.floor_double(maid.posY);
        int sz = maid.isHomeMode() && maid.hasHome() ? maid.getHomePosition().posZ : MathHelper.floor_double(maid.posZ);
        int rangeSq = range * range;
        List<TileEntity> nearby = new ArrayList<>();
        for (int cx = (sx - range) >> 4; cx <= (sx + range) >> 4; cx++) {
            for (int cz = (sz - range) >> 4; cz <= (sz + range) >> 4; cz++) {
                if (!world.getChunkProvider()
                    .chunkExists(cx, cz)) {
                    continue;
                }
                for (TileEntity tile : world.getChunkFromChunkCoords(cx, cz).chunkTileEntityMap.values()) {
                    // PORT: upstream PoiManager#getInRange includes all three block-coordinate axes.
                    if (distanceSq(sx, sy, sz, tile.xCoord, tile.yCoord, tile.zCoord) <= rangeSq && usable(tile)) {
                        nearby.add(tile);
                    }
                }
            }
        }
        return nearby;
    }

    private static double distanceSq(double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {
        double dx = fromX - toX;
        double dy = fromY - toY;
        double dz = fromZ - toZ;
        return dx * dx + dy * dy + dz * dz;
    }

    private int preference(TileEntity tile) {
        return tile instanceof TileEntityJoy ? 1 : 0;
    }

    private boolean usable(TileEntity tile) {
        if (tile.isInvalid() || !maid.isWithinHomeDistance(tile.xCoord, tile.yCoord, tile.zCoord)) {
            return false;
        }
        if (tile instanceof TileEntityMaidBed) {
            return activity == MaidActivity.REST
                && !BlockMaidBed.isOccupied(maid.worldObj.getBlockMetadata(tile.xCoord, tile.yCoord, tile.zCoord))
                && !occupied(tile, EntitySit.MAID_BED);
        }
        if (tile instanceof TileEntityJoy) {
            return activity == MaidActivity.IDLE && tile.getBlockType() instanceof BlockJoy joy
                && !EntitySit.hasSeat(maid.worldObj, tile.xCoord, tile.yCoord, tile.zCoord, joy.joyType());
        }
        if (!maid.canTakeHomeMeal() || maid.ticksExisted - nextMealAttempt < 0) {
            return false;
        }
        if (tile instanceof TileEntitySnackCabinet cabinet) {
            return maid.getHealth() < maid.getMaxHealth() && meal.hasFood(cabinet, 0);
        }
        if (tile instanceof TileEntityPicnicMat mat) {
            return activity == MaidActivity.IDLE && maid.canTakePicnicMeal()
                && mat.isCenter()
                && mat.findFreeSeat() != null;
        }
        return false;
    }

    private boolean occupied(TileEntity tile, String kind) {
        return EntitySit.hasSeat(maid.worldObj, tile.xCoord, tile.yCoord, tile.zCoord, kind);
    }

    @Override
    public void startExecuting() {
        if (path != null) {
            maid.getNavigator()
                .setPath(path, HOME_ACTIVITY_SPEED);
        }
    }

    @Override
    public boolean continueExecuting() {
        if (takingMeal) {
            return meal.isActive() && maid.isEntityAlive()
                && !maid.isSitting()
                && !maid.isSleeping()
                && maid.hurtTime == 0
                && maid.ridingEntity == mealMount
                && maid.getBrain()
                    .getBaseActivity() == mealActivity
                && target != null
                && !target.isInvalid()
                && maid.worldObj.blockExists(target.xCoord, target.yCoord, target.zCoord)
                && maid.worldObj.getTileEntity(target.xCoord, target.yCoord, target.zCoord) == target;
        }
        return !finished && canMove()
            && activity == maid.getBrain()
                .getActivity()
            && (target == null || usable(target))
            && (inReach(target, reachX, reachY, reachZ, reachSq) || !maid.getNavigator()
                .noPath());
    }

    @Override
    public void updateTask() {
        if (takingMeal) {
            return;
        }
        if (!inReach(target, reachX, reachY, reachZ, reachSq)) {
            return;
        }
        finished = true;
        if (target == null) {
            visitedSchedule = schedulePoint();
            return;
        }
        if (!usable(target)) {
            return;
        }
        if (target instanceof TileEntityMaidBed) {
            sit(EntitySit.MAID_BED, target.xCoord + 0.5D, target.yCoord + 0.82D, target.zCoord + 0.5D);
        } else if (target instanceof TileEntityJoy && target.getBlockType() instanceof BlockJoy joy) {
            joy.trySit(maid.worldObj, target.xCoord, target.yCoord, target.zCoord, maid);
        } else if (target instanceof TileEntityPicnicMat mat) {
            int[] seat = mat.findFreeSeat();
            if (seat != null
                && sit(EntitySit.HOME_MEAL, seat[0], mat.yCoord + TileEntityPicnicMat.SEAT_HEIGHT, seat[1])) {
                eat(mat.getMealInventory(), TileEntityPicnicMat.FIRST_FOOD_SLOT);
            }
        } else if (target instanceof TileEntitySnackCabinet cabinet) {
            if (maid.canTakeHomeMeal() && maid.getHealth() < maid.getMaxHealth()) {
                eat(cabinet, 0);
            }
        }
    }

    private boolean sit(String kind, double seatX, double seatY, double seatZ) {
        if (maid.isBoardingOnCooldown()) {
            return false;
        }
        World world = maid.worldObj;
        EntitySit seat = new EntitySit(world, seatX, seatY, seatZ, kind, target.xCoord, target.yCoord, target.zCoord);
        int meta = world.getBlockMetadata(target.xCoord, target.yCoord, target.zCoord);
        seat.rotationYaw = EntitySit.MAID_BED.equals(kind) ? BlockMaidBed.sleepYaw(meta)
            : (float) (Math.atan2(target.zCoord + 0.5D - seatZ, target.xCoord + 0.5D - seatX) * 180 / Math.PI) - 90;
        if (!world.spawnEntityInWorld(seat)) {
            return false;
        }
        maid.mountEntity(seat);
        if (EntitySit.MAID_BED.equals(kind)) {
            BlockMaidBed.setOccupied(world, target.xCoord, target.yCoord, target.zCoord, true);
            if (maid.ridingEntity == seat) {
                maid.onMaidBedEntered();
            }
        }
        return true;
    }

    private void eat(IInventory inventory, int start) {
        takingMeal = meal.start(inventory, start);
        if (takingMeal) {
            mealMount = maid.ridingEntity;
            mealActivity = maid.getBrain()
                .getBaseActivity();
            finished = false;
        } else {
            // PORT: upstream checks food after sitting, so an empty mat can show its feedback bubble.
            // Wait before choosing another meal target when food or storage space was unavailable.
            nextMealAttempt = maid.ticksExisted + MEAL_RETRY_DELAY;
        }
    }

    @Override
    public void resetTask() {
        meal.reset();
        takingMeal = false;
        mealMount = null;
        mealActivity = null;
        target = null;
        path = null;
        maid.getNavigator()
            .clearPathEntity();
    }
}
