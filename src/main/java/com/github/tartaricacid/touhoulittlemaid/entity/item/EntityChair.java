package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

/**
 * PORT: upstream {@code entity/item/EntityChair}. The 1.20 entity extends
 * {@code AbstractEntityFromItem} and renders a model from the chair model
 * pack. DataWatcher synchronizes the model, height, owner and riding flags;
 * shift-right-click opens the chair configuration GUI.
 */
public class EntityChair extends Entity {

    private static final int DATA_MODEL_ID = 20;
    private static final int DATA_MOUNTED_HEIGHT = 21;
    private static final int DATA_FLAGS = 22;
    private static final int DATA_OWNER = 23;

    private static final int FLAG_CAN_RIDE = 1;
    private static final int FLAG_NO_GRAVITY = 1 << 1;

    private static final String MODEL_ID_TAG = "ModelId";
    private static final String MOUNTED_HEIGHT_TAG = "MountedHeight";
    private static final String TAMEABLE_CAN_RIDE_TAG = "TameableCanRide";
    private static final String NO_GRAVITY_TAG = "IsNoGravity";
    private static final String OWNER_TAG = "OwnerUUID";

    public EntityChair(World world) {
        super(world);
        setSize(0.875F, 0.5F);
    }

    public EntityChair(World world, double x, double y, double z, float yaw) {
        this(world);
        setPosition(x, y, z);
        this.rotationYaw = yaw;
        this.prevRotationYaw = yaw;
    }

    public static AxisAlignedBB boxAt(double x, double y, double z) {
        return AxisAlignedBB.getBoundingBox(x - 0.4375D, y, z - 0.4375D, x + 0.4375D, y + 0.5D, z + 0.4375D);
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DATA_MODEL_ID, ItemChair.DEFAULT_MODEL_ID);
        this.dataWatcher.addObject(DATA_MOUNTED_HEIGHT, Float.floatToIntBits(0.0F));
        this.dataWatcher.addObject(DATA_FLAGS, (byte) FLAG_CAN_RIDE);
        this.dataWatcher.addObject(DATA_OWNER, "");
    }

    @Override
    public double getMountedYOffset() {
        return getMountedHeight();
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (worldObj.isRemote) {
            return;
        }
        if (!isNoGravity()) {
            motionY -= 0.04D;
            moveEntity(0, motionY, 0);
            motionY *= 0.98D;
            if (onGround) {
                motionY = 0;
            }
        } else {
            motionY = 0;
        }
        if (riddenByEntity instanceof EntityMaid maid) {
            if (!isTameableCanRide() || maid.isSitting()
                || maid.hurtTime > 0
                || maid.getBrain()
                    .getActivity() != MaidActivity.IDLE && !isFishingWorkPoint(maid)) {
                maid.mountEntity(null);
            } else {
                maid.rotationYaw = rotationYaw;
                maid.rotationYawHead = rotationYaw;
            }
        }
        if (riddenByEntity != null || !isTameableCanRide() || ticksExisted % 10 != 0) {
            return;
        }
        for (Object entry : worldObj.getEntitiesWithinAABB(EntityTameable.class, boundingBox.expand(0, 0.5D, 0))) {
            EntityTameable pet = (EntityTameable) entry;
            if (!pet.isTamed() || pet.isSitting()
                || pet.ridingEntity != null
                || !pet.isEntityAlive()
                || (!getOwner().isEmpty() && !getOwner().equals(pet.func_152113_b()))
                || (pet instanceof EntityMaid maid && (maid.hurtTime > 0 || maid.getBrain()
                    .getActivity() != MaidActivity.IDLE))) {
                continue;
            }
            pet.mountEntity(this);
            break;
        }
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        if (player.isSneaking()) {
            if (!this.worldObj.isRemote && canConfigure(player)) {
                player.openGui(TouhouLittleMaid.INSTANCE, MaidGuiHandler.CHAIR, this.worldObj, getEntityId(), 0, 0);
            }
            return true;
        }
        if (!this.worldObj.isRemote && this.riddenByEntity == null && player.ridingEntity == null) {
            player.mountEntity(this);
        }
        return true;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (this.worldObj.isRemote) {
            return false;
        }
        Entity attacker = source.getEntity();
        if (attacker instanceof EntityPlayer player
            && (GeneralConfig.chairCanDestroyedByAnyone || canConfigure(player))) {
            dropChair();
            setDead();
            return true;
        }
        return false;
    }

    private boolean canConfigure(EntityPlayer player) {
        String owner = getOwner();
        return owner.isEmpty() || owner.equals(
            player.getUniqueID()
                .toString());
    }

    private boolean isFishingWorkPoint(EntityMaid maid) {
        return com.github.tartaricacid.touhoulittlemaid.task.TaskFishing.ID.equals(maid.getTaskId()) && maid.getBrain()
            .getActivity() == MaidActivity.WORK;
    }

    private void dropChair() {
        ItemChair.Data data = new ItemChair.Data(getModelId(), getMountedHeight(), isTameableCanRide(), isNoGravity());
        ItemStack stack = ItemChair.setData(new ItemStack(ModItems.CHAIR), data);
        entityDropItem(stack, 0.0F);
    }

    /**
     * PORT: upstream {@code isPickable()} is client-only. 1.7.10 needs the
     * colliding box for the client ray trace, but must not block movement on
     * the server.
     */
    @Override
    public boolean canBeCollidedWith() {
        return this.worldObj.isRemote;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public void applyEntityCollision(Entity entity) {}

    @Override
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int rotation) {}

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        if (tag.hasKey(MODEL_ID_TAG)) {
            setModelId(tag.getString(MODEL_ID_TAG));
        }
        if (tag.hasKey(MOUNTED_HEIGHT_TAG)) {
            setMountedHeight(tag.getFloat(MOUNTED_HEIGHT_TAG));
        }
        if (tag.hasKey(TAMEABLE_CAN_RIDE_TAG)) {
            setTameableCanRide(tag.getBoolean(TAMEABLE_CAN_RIDE_TAG));
        }
        if (tag.hasKey(NO_GRAVITY_TAG)) {
            setNoGravity(tag.getBoolean(NO_GRAVITY_TAG));
        }
        if (tag.hasKey(OWNER_TAG)) {
            setOwner(tag.getString(OWNER_TAG));
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setString(MODEL_ID_TAG, getModelId());
        tag.setFloat(MOUNTED_HEIGHT_TAG, getMountedHeight());
        tag.setBoolean(TAMEABLE_CAN_RIDE_TAG, isTameableCanRide());
        tag.setBoolean(NO_GRAVITY_TAG, isNoGravity());
        tag.setString(OWNER_TAG, getOwner());
    }

    public String getModelId() {
        return this.dataWatcher.getWatchableObjectString(DATA_MODEL_ID);
    }

    public void setModelId(String modelId) {
        this.dataWatcher.updateObject(DATA_MODEL_ID, modelId == null ? ItemChair.DEFAULT_MODEL_ID : modelId);
    }

    public float getMountedHeight() {
        return Float.intBitsToFloat(this.dataWatcher.getWatchableObjectInt(DATA_MOUNTED_HEIGHT));
    }

    public void setMountedHeight(float height) {
        this.dataWatcher.updateObject(
            DATA_MOUNTED_HEIGHT,
            Float.floatToIntBits(Float.isFinite(height) ? MathHelper.clamp_float(height, -0.5F, 2.5F) : 0));
    }

    public boolean isTameableCanRide() {
        return (this.dataWatcher.getWatchableObjectByte(DATA_FLAGS) & FLAG_CAN_RIDE) != 0;
    }

    public void setTameableCanRide(boolean canRide) {
        int flags = this.dataWatcher.getWatchableObjectByte(DATA_FLAGS);
        this.dataWatcher.updateObject(DATA_FLAGS, (byte) (canRide ? flags | FLAG_CAN_RIDE : flags & ~FLAG_CAN_RIDE));
    }

    public boolean isNoGravity() {
        return (this.dataWatcher.getWatchableObjectByte(DATA_FLAGS) & FLAG_NO_GRAVITY) != 0;
    }

    public void setNoGravity(boolean noGravity) {
        int flags = this.dataWatcher.getWatchableObjectByte(DATA_FLAGS);
        this.dataWatcher
            .updateObject(DATA_FLAGS, (byte) (noGravity ? flags | FLAG_NO_GRAVITY : flags & ~FLAG_NO_GRAVITY));
    }

    public String getOwner() {
        return this.dataWatcher.getWatchableObjectString(DATA_OWNER);
    }

    public void setOwner(String owner) {
        this.dataWatcher.updateObject(DATA_OWNER, owner == null ? "" : owner);
    }
}
