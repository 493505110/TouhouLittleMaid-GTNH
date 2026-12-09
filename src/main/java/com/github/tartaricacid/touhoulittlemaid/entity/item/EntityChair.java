package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.ChairAnimatable;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code entity/item/EntityChair}. The 1.20 entity extends
 * {@code AbstractEntityFromItem} and renders a model from the chair model
 * pack. DataWatcher synchronizes the model, height, owner and riding flags;
 * shift-right-click opens the chair configuration GUI.
 */
public class EntityChair extends AbstractEntityFromItem {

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

    @SideOnly(Side.CLIENT)
    private ChairAnimatable animatable;

    private int clientMoveTicks;
    private double clientX;
    private double clientY;
    private double clientZ;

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

    @Override
    protected void entityInit() {
        super.entityInit();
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
            if (clientMoveTicks > 0) {
                double fraction = 1.0D / clientMoveTicks--;
                setPosition(
                    posX + (clientX - posX) * fraction,
                    posY + (clientY - posY) * fraction,
                    posZ + (clientZ - posZ) * fraction);
            }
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
                    .getBaseActivity() != MaidActivity.IDLE && !isFishingWorkPoint(maid)) {
                maid.mountEntity(null);
            } else {
                maid.rotationYaw = rotationYaw;
                maid.rotationYawHead = rotationYaw;
            }
        }
        if (riddenByEntity != null || !isTameableCanRide()) {
            return;
        }
        // PORT: upstream EntityChair#pushEntities scans ordinary tameable animals every tick, only above the seat.
        for (Object entry : worldObj.getEntitiesWithinAABB(EntityTameable.class, boundingBox.addCoord(0, 0.5D, 0))) {
            EntityTameable pet = (EntityTameable) entry;
            if (pet.isSitting() || pet.ridingEntity != null || pet.riddenByEntity != null || !pet.isEntityAlive()
            // The maid-specific lifecycle is audited separately from ordinary pet boarding.
                || (pet instanceof EntityMaid maid && (ticksExisted % 10 != 0 || !maid.isTamed()
                    || !getOwner().isEmpty() && !getOwner().equals(maid.func_152113_b())
                    || maid.isBoardingOnCooldown()
                    || maid.hurtTime > 0
                    || maid.getBrain()
                        .getBaseActivity() != MaidActivity.IDLE))) {
                continue;
            }
            pet.mountEntity(this);
            break;
        }
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        if (player.isSneaking()) {
            if (interactNameTag(player)) {
                return true;
            }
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
    protected boolean canRecover(EntityPlayer player) {
        return GeneralConfig.chairCanDestroyedByAnyone || canConfigure(player);
    }

    public boolean canConfigure(EntityPlayer player) {
        String owner = getOwner();
        return owner.isEmpty() || owner.equals(
            player.getUniqueID()
                .toString());
    }

    private boolean isFishingWorkPoint(EntityMaid maid) {
        return com.github.tartaricacid.touhoulittlemaid.task.TaskFishing.ID.equals(maid.getTaskId()) && maid.getBrain()
            .getBaseActivity() == MaidActivity.WORK;
    }

    @Override
    protected ItemStack createDrop() {
        ItemChair.Data data = new ItemChair.Data(getModelId(), getMountedHeight(), isTameableCanRide(), isNoGravity());
        return ItemChair.setData(new ItemStack(ModItems.CHAIR), data);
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
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int ticks) {
        // PORT: native LivingEntity interpolation — Entity's base callback pushes colliding chairs upward.
        // Position-only S14 packets reuse these angles, so retain the last network rotation immediately.
        setRotation(yaw, pitch);
        if (!worldObj.isRemote || ticks <= 0) {
            clientMoveTicks = 0;
            setPosition(x, y, z);
            return;
        }
        clientX = x;
        clientY = y;
        clientZ = z;
        clientMoveTicks = ticks;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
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
        super.writeEntityToNBT(tag);
        tag.setString(MODEL_ID_TAG, getModelId());
        tag.setFloat(MOUNTED_HEIGHT_TAG, getMountedHeight());
        tag.setBoolean(TAMEABLE_CAN_RIDE_TAG, isTameableCanRide());
        tag.setBoolean(NO_GRAVITY_TAG, isNoGravity());
        tag.setString(OWNER_TAG, getOwner());
    }

    public String getModelId() {
        return this.dataWatcher.getWatchableObjectString(DATA_MODEL_ID);
    }

    @SideOnly(Side.CLIENT)
    public ChairAnimatable getAnimatable(ResourceLocation id) {
        if (this.animatable == null || !this.animatable.getModelLocation()
            .equals(id)) {
            this.animatable = new ChairAnimatable(this, id);
        }
        return this.animatable;
    }

    public void applyModelData(ItemChair.Data data) {
        setModelId(data.getModelId());
        setMountedHeight(data.getHeight());
        setTameableCanRide(data.isCanRide());
        setNoGravity(data.isNoGravity());
        if (!isTameableCanRide() && this.riddenByEntity != null) {
            this.riddenByEntity.mountEntity(null);
        }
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
