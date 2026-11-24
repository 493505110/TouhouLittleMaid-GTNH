package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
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
    private static final double REACH_SQ = 2.25D;
    private static final int CAKE_RANGE = 5;
    private static final int CAKE_COOLDOWN = 45 * 20;
    private static final int CAKE_SERVINGS = 6;
    private static final int[][] ADJACENT = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };

    private final EntityMaid maid;
    private TileEntity target;
    private PathEntity path;
    private MaidActivity activity;
    private int[] visitedSchedule;
    private int x;
    private int y;
    private int z;
    private int cooldown;
    private long nextCakeCheck;
    private boolean finished;

    public EntityAIMaidHome(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--cooldown > 0 || !canMove()) {
            return false;
        }
        cooldown = 40;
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
                .thenComparingDouble(
                    tile -> maid.getDistanceSq(tile.xCoord + 0.5D, tile.yCoord + 0.5D, tile.zCoord + 0.5D)));
        for (TileEntity tile : candidates) {
            if (tile instanceof TileEntityMaidBed || tile instanceof TileEntitySnackCabinet
                || tile instanceof TileEntityJoy) {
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

    private boolean canMove() {
        MaidActivity current = maid.getBrain()
            .getActivity();
        return maid.isTamed() && !maid.isSitting()
            && maid.ridingEntity == null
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
        double distance = maid.getDistanceSq(x + 0.5D, y, z + 0.5D);
        PathEntity trial = distance <= REACH_SQ ? null
            : maid.getNavigator()
                .getPathToXYZ(x + 0.5D, y, z + 0.5D);
        if (distance > REACH_SQ) {
            PathPoint end = trial == null ? null : trial.getFinalPathPoint();
            if (end == null || Math.abs(end.xCoord - x) > 1
                || Math.abs(end.yCoord - y) > 1
                || Math.abs(end.zCoord - z) > 1) {
                return false;
            }
        }
        target = tile;
        path = trial;
        this.x = x;
        this.y = y;
        this.z = z;
        finished = false;
        return true;
    }

    private List<TileEntity> nearbyTiles() {
        World world = maid.worldObj;
        int sx = MathHelper.floor_double(maid.posX);
        int sz = MathHelper.floor_double(maid.posZ);
        List<TileEntity> nearby = new ArrayList<>();
        for (int cx = (sx - SEARCH_RANGE) >> 4; cx <= (sx + SEARCH_RANGE) >> 4; cx++) {
            for (int cz = (sz - SEARCH_RANGE) >> 4; cz <= (sz + SEARCH_RANGE) >> 4; cz++) {
                if (!world.getChunkProvider()
                    .chunkExists(cx, cz)) {
                    continue;
                }
                for (TileEntity tile : world.getChunkFromChunkCoords(cx, cz).chunkTileEntityMap.values()) {
                    if (maid.getDistanceSq(tile.xCoord + 0.5D, tile.yCoord + 0.5D, tile.zCoord + 0.5D)
                        <= SEARCH_RANGE * SEARCH_RANGE && usable(tile)) {
                        nearby.add(tile);
                    }
                }
            }
        }
        return nearby;
    }

    private int preference(TileEntity tile) {
        return tile instanceof TileEntitySnackCabinet ? 1 : 0;
    }

    private boolean usable(TileEntity tile) {
        if (tile.isInvalid() || !maid.isWithinHomeDistance(tile.xCoord, tile.yCoord, tile.zCoord)) {
            return false;
        }
        if (tile instanceof TileEntityMaidBed) {
            return activity == MaidActivity.REST && !occupied(tile, EntitySit.MAID_BED);
        }
        if (tile instanceof TileEntityJoy) {
            return activity == MaidActivity.IDLE && tile.getBlockType() instanceof BlockJoy joy
                && !EntitySit.hasSeat(maid.worldObj, tile.xCoord, tile.yCoord, tile.zCoord, joy.joyType());
        }
        if (tile instanceof TileEntitySnackCabinet cabinet) {
            return canUseCake(cabinet)
                || maid.canTakeHomeMeal() && maid.getHealth() < maid.getMaxHealth() && foodSlot(cabinet, 0) >= 0;
        }
        if (!maid.canTakeHomeMeal()) {
            return false;
        }
        if (tile instanceof TileEntityPicnicMat mat) {
            return activity == MaidActivity.IDLE && maid.canTakePicnicMeal()
                && mat.isCenter()
                && foodSlot(mat, TileEntityPicnicMat.FIRST_FOOD_SLOT) >= 0
                && mat.findFreeSeat() != null;
        }
        return false;
    }

    // PORT: upstream entity/ai/edible/CakeEdible — the snack cabinet stands in
    // for the snack stand tag, and vanilla 1.7.10 stores bites in metadata.
    private boolean canUseCake(TileEntitySnackCabinet cabinet) {
        World world = maid.worldObj;
        int x = cabinet.xCoord;
        int y = cabinet.yCoord + 1;
        int z = cabinet.zCoord;
        return (activity == MaidActivity.IDLE || activity == MaidActivity.WORK)
            && world.getTotalWorldTime() >= nextCakeCheck
            && world.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")
            && maid.getDistanceSq(x + 0.5D, y, z + 0.5D) <= CAKE_RANGE * CAKE_RANGE
            && (world.getBlock(x, y, z) == Blocks.cake || canPlaceCake(x, y, z) && cakeSlot() >= 0);
    }

    private boolean canPlaceCake(int x, int y, int z) {
        return maid.worldObj.isAirBlock(x, y, z) && Blocks.cake.canPlaceBlockAt(maid.worldObj, x, y, z)
            && (x != MathHelper.floor_double(maid.posX) || y != MathHelper.floor_double(maid.posY)
                || z != MathHelper.floor_double(maid.posZ));
    }

    private int cakeSlot() {
        return maid.getMaidInventory()
            .findItem(stack -> stack.getItem() == Items.cake);
    }

    private boolean useCake(TileEntitySnackCabinet cabinet) {
        if (!canUseCake(cabinet)) {
            return false;
        }
        World world = maid.worldObj;
        int x = cabinet.xCoord;
        int y = cabinet.yCoord + 1;
        int z = cabinet.zCoord;
        if (world.getBlock(x, y, z) == Blocks.cake) {
            int bites = world.getBlockMetadata(x, y, z) + 1;
            boolean consumed = bites >= CAKE_SERVINGS ? world.setBlockToAir(x, y, z)
                : world.setBlockMetadataWithNotify(x, y, z, bites, 2);
            if (!consumed) {
                return false;
            }
            maid.recordCakeBite();
            world.playSoundAtEntity(maid, "random.eat", 0.6F, 1.0F);
        } else {
            int slot = cakeSlot();
            if (slot < 0 || !world.setBlock(x, y, z, Blocks.cake)) {
                return false;
            }
            maid.getMaidInventory()
                .decrStackSize(slot, 1);
        }
        nextCakeCheck = world.getTotalWorldTime() + CAKE_COOLDOWN;
        maid.swingItem();
        return true;
    }

    private static int foodSlot(IInventory inventory, int start) {
        for (int i = start; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null && stack.stackSize > 0
                && stack.getItem() instanceof ItemFood food
                && food.func_150905_g(stack) > 0
                && !GeneralConfig.matchesMealBlacklist(
                    stack,
                    GeneralConfig.maidHomeMealsBlockList,
                    GeneralConfig.maidHomeMealsBlockListRegex)) {
                return i;
            }
        }
        return -1;
    }

    private boolean occupied(TileEntity tile, String kind) {
        return EntitySit.hasSeat(maid.worldObj, tile.xCoord, tile.yCoord, tile.zCoord, kind);
    }

    @Override
    public void startExecuting() {
        if (path != null) {
            maid.getNavigator()
                .setPath(path, EntityMaid.FOLLOW_SPEED);
        }
    }

    @Override
    public boolean continueExecuting() {
        return !finished && canMove()
            && activity == maid.getBrain()
                .getActivity()
            && (target == null || usable(target))
            && (maid.getDistanceSq(x + 0.5D, y, z + 0.5D) <= REACH_SQ || !maid.getNavigator()
                .noPath());
    }

    @Override
    public void updateTask() {
        if (maid.getDistanceSq(x + 0.5D, y, z + 0.5D) > REACH_SQ) {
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
            sit(EntitySit.MAID_BED, target.xCoord, target.yCoord + 0.82D, target.zCoord);
        } else if (target instanceof TileEntityJoy && target.getBlockType() instanceof BlockJoy joy) {
            joy.trySit(maid.worldObj, target.xCoord, target.yCoord, target.zCoord, maid);
        } else if (target instanceof TileEntityPicnicMat mat) {
            int[] seat = mat.findFreeSeat();
            if (seat != null && sit(EntitySit.HOME_MEAL, seat[0], mat.yCoord + 0.28D, seat[1])) {
                eat(mat, TileEntityPicnicMat.FIRST_FOOD_SLOT);
            }
        } else if (target instanceof TileEntitySnackCabinet cabinet) {
            if (!useCake(cabinet) && maid.canTakeHomeMeal() && maid.getHealth() < maid.getMaxHealth()) {
                eat(cabinet, 0);
            }
        }
    }

    private boolean sit(String kind, int seatX, double seatY, int seatZ) {
        World world = maid.worldObj;
        EntitySit seat = new EntitySit(
            world,
            seatX + 0.5D,
            seatY,
            seatZ + 0.5D,
            kind,
            target.xCoord,
            target.yCoord,
            target.zCoord);
        int meta = world.getBlockMetadata(target.xCoord, target.yCoord, target.zCoord);
        seat.rotationYaw = EntitySit.MAID_BED.equals(kind) ? BlockMaidBed.sleepYaw(meta)
            : (float) (Math.atan2(target.zCoord - seatZ, target.xCoord - seatX) * 180 / Math.PI) - 90;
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
        int slot = foodSlot(inventory, start);
        if (slot < 0) {
            return;
        }
        ItemStack meal = inventory.decrStackSize(slot, 1);
        if (meal != null && meal.getItem() instanceof ItemFood food) {
            maid.heal(food.func_150905_g(meal));
            maid.recordHomeMeal();
            if (inventory instanceof TileEntityPicnicMat) {
                maid.recordPicnicMeal(meal, food);
            }
            maid.worldObj.playSoundAtEntity(maid, "random.eat", 0.6F, 1.0F);
            ItemStack remainder = meal.getItem()
                .getContainerItem(meal);
            if (remainder != null) {
                ItemStack excess = maid.getMaidInventory()
                    .addItemStackToInventory(remainder);
                if (excess != null && excess.stackSize > 0) {
                    maid.entityDropItem(excess, 0.0F);
                }
            }
        }
    }

    @Override
    public void resetTask() {
        target = null;
        path = null;
        maid.getNavigator()
            .clearPathEntity();
    }
}
