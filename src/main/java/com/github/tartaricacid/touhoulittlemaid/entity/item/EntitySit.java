package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.block.BlockJoy;
import com.github.tartaricacid.touhoulittlemaid.block.BlockMaidBed;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code entity/item/EntitySit}. The 1.20 entity uses
 * {@code Activity} is replaced by the port's maid schedule. Joy rewards use
 * persistent per-type cooldowns and an empty seat disappears after ten ticks.
 */
public class EntitySit extends Entity {

    public static final String MAID_BED = "MaidBed";
    public static final String HOME_MEAL = "OnHomeMeal";
    public static final String BOARD_GAME = "Gomoku";
    private static final int DATA_SIT_TYPE = 20;
    private static final String SIT_TYPE_NBT = "SitJoyType";
    private static final String BLOCK_POS_NBT = "AssociatedBlockPos";

    private int passengerTick;
    private int maidSeatTicks;
    private int associatedX;
    private int associatedY;
    private int associatedZ;

    public EntitySit(World world) {
        super(world);
        setSize(0.5F, 0.1F);
        this.noClip = true;
    }

    public EntitySit(World world, double x, double y, double z, String joyType, int blockX, int blockY, int blockZ) {
        this(world);
        setPosition(x, y, z);
        setJoyType(joyType);
        this.associatedX = blockX;
        this.associatedY = blockY;
        this.associatedZ = blockZ;
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DATA_SIT_TYPE, "");
    }

    @Override
    public double getMountedYOffset() {
        return -0.25D;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote) {
            return;
        }
        if (this.posY < -64.0D) {
            setDead();
            return;
        }
        if (this.riddenByEntity == null) {
            if (++this.passengerTick > 10) {
                setDead();
            }
            return;
        }
        if (worldObj.getTileEntity(
            associatedX,
            associatedY,
            associatedZ) instanceof com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy joy
            && joy.getSitEntityId() != getEntityId()) {
            joy.setSitEntityId(getEntityId());
        }
        this.passengerTick = 0;
        if (this.riddenByEntity instanceof EntityMaid) {
            tickMaid((EntityMaid) this.riddenByEntity);
        }
    }

    private void tickMaid(EntityMaid maid) {
        boolean joy = worldObj.getBlock(associatedX, associatedY, associatedZ) instanceof BlockJoy block
            && block.joyType()
                .equals(getJoyType());
        boolean generalJoy = !MAID_BED.equals(getJoyType()) && !HOME_MEAL.equals(getJoyType())
            && !BOARD_GAME.equals(getJoyType());
        if (generalJoy && !joy) {
            maid.mountEntity(null);
            setDead();
            return;
        }
        if (BOARD_GAME.equals(getJoyType()) && !(worldObj.getTileEntity(
            associatedX,
            associatedY,
            associatedZ) instanceof com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard)) {
            maid.mountEntity(null);
            setDead();
            return;
        }
        boolean bed = MAID_BED.equals(getJoyType());
        if (bed || HOME_MEAL.equals(getJoyType())) {
            MaidActivity activity = maid.getBrain()
                .getBaseActivity();
            boolean wrongActivity = activity != (bed ? MaidActivity.REST : MaidActivity.IDLE);
            boolean missing = !worldObj.blockExists(associatedX, associatedY, associatedZ)
                || worldObj.getBlock(associatedX, associatedY, associatedZ)
                    != (bed ? ModBlocks.MAID_BED : ModBlocks.PICNIC_MAT);
            if (wrongActivity || missing
                || maid.hurtTime > 0
                || !maid.isEntityAlive()
                || (!bed && maidSeatTicks >= 100 && !maid.isUsingItem())) {
                maid.mountEntity(null);
                setDead();
                return;
            }
            maidSeatTicks++;
        }
        if (!bed && ticksExisted % 20 == 0) {
            maid.applyJoyFavorability(getJoyType());
            if (generalJoy || BOARD_GAME.equals(getJoyType())) {
                // PORT: upstream getScheduleDetail reads the day schedule, independently of Brain PANIC.
                MaidActivity activity = maid.getSchedule()
                    .getActivityAt(worldObj.getWorldTime());
                IMaidTask task = maid.getTask();
                if (activity != MaidActivity.IDLE
                    && (activity != MaidActivity.WORK || !task.canSitInJoy(maid, getJoyType()))) {
                    maid.mountEntity(null);
                    setDead();
                    return;
                }
            }
        }
        maid.rotationYaw = this.rotationYaw;
        maid.rotationYawHead = this.rotationYaw;
    }

    public static boolean hasSeat(World world, int x, int y, int z, String kind) {
        return findSeat(world, x, y, z, kind) != null;
    }

    public static EntitySit findSeat(World world, int x, int y, int z, String kind) {
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(x - 2, y - 1, z - 2, x + 3, y + 2, z + 3);
        for (Object entry : world.getEntitiesWithinAABB(EntitySit.class, area)) {
            EntitySit seat = (EntitySit) entry;
            if (!seat.isDead && kind.equals(seat.getJoyType())
                && seat.associatedX == x
                && seat.associatedY == y
                && seat.associatedZ == z) {
                return seat;
            }
        }
        return null;
    }

    @Override
    public void setDead() {
        if (!worldObj.isRemote && riddenByEntity != null) {
            riddenByEntity.mountEntity(null);
        }
        if (!worldObj.isRemote && MAID_BED.equals(getJoyType())) {
            BlockMaidBed.setOccupied(worldObj, associatedX, associatedY, associatedZ, false);
        }
        super.setDead();
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public void onStruckByLightning(EntityLightningBolt lightningBolt) {}

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public void moveEntity(double x, double y, double z) {}

    @Override
    public void applyEntityCollision(Entity entity) {}

    @Override
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int rotation) {}

    @Override
    public void setInWeb() {}

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        if (tag.hasKey(SIT_TYPE_NBT)) {
            setJoyType(tag.getString(SIT_TYPE_NBT));
        }
        if (tag.hasKey(BLOCK_POS_NBT)) {
            int[] pos = tag.getIntArray(BLOCK_POS_NBT);
            if (pos.length >= 3) {
                this.associatedX = pos[0];
                this.associatedY = pos[1];
                this.associatedZ = pos[2];
            }
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (!getJoyType().isEmpty()) {
            tag.setString(SIT_TYPE_NBT, getJoyType());
        }
        tag.setIntArray(BLOCK_POS_NBT, new int[] { this.associatedX, this.associatedY, this.associatedZ });
    }

    public String getJoyType() {
        return this.dataWatcher.getWatchableObjectString(DATA_SIT_TYPE);
    }

    public void setJoyType(String type) {
        this.dataWatcher.updateObject(DATA_SIT_TYPE, type == null ? "" : type);
    }
}
