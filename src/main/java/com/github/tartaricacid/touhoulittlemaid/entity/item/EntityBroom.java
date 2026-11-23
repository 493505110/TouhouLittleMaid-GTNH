package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code entity/item/EntityBroom} plus
 * {@code entity/item/control/PlayerBroomControl}. The 1.20 broom supports two
 * passengers (player + maid) through the passenger list. In 1.7.10 the player
 * rides the broom itself and the maid rides a synced, invisible seat.
 *
 * <p>
 * On 1.7.10 the rider's strafe/forward/jump/sneak inputs already reach the
 * server every tick through {@code C0CPacketInput} while riding, so the broom
 * reads them directly from the rider instead of needing a custom packet.
 * </p>
 */
public class EntityBroom extends AbstractEntityFromItem {

    private static final int DATA_OWNER = 20;
    private static final int DATA_SEAT = 21;
    private static final String OWNER_TAG = "OwnerUUID";

    private static final float INPUT_EPSILON = 1e-4F;

    private EntityBroomSeat passengerSeat;
    private int clientMoveTicks;
    private double clientX;
    private double clientY;
    private double clientZ;
    private float clientYaw;
    private float clientPitch;

    public EntityBroom(World world) {
        super(world);
        setSize(1.375F, 0.5625F);
    }

    public EntityBroom(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_OWNER, "");
        this.dataWatcher.addObject(DATA_SEAT, -1);
    }

    public String getOwner() {
        return this.dataWatcher.getWatchableObjectString(DATA_OWNER);
    }

    public void setOwner(String owner) {
        this.dataWatcher.updateObject(DATA_OWNER, owner == null ? "" : owner);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (worldObj.isRemote) {
            if (clientMoveTicks > 0) {
                interpolateClientPosition();
            }
        } else if (!isDead) {
            tickPassenger();
            boolean hasMaid = getMaidPassenger() != null;
            if (riddenByEntity instanceof EntityPlayer player) {
                setRotation(player.rotationYaw, player.rotationPitch);
            }
            if (hasMaid && riddenByEntity instanceof EntityPlayer player) {
                updateFlight(player);
            } else {
                updateFalling();
            }
            if (hasMaid) {
                // The upper section must clear ceilings when carrying a maid.
                boundingBox.maxY += 1.0D;
                try {
                    moveEntity(motionX, motionY, motionZ);
                } finally {
                    boundingBox.maxY -= 1.0D;
                }
            } else {
                moveEntity(motionX, motionY, motionZ);
            }
        }
        updateRiderPosition();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int ticks) {
        if (ticks <= 0 || getDistanceSq(x, y, z) > 64.0D) {
            clientMoveTicks = 0;
            super.setPositionAndRotation2(x, y, z, yaw, pitch, ticks);
            return;
        }
        clientX = x;
        clientY = y;
        clientZ = z;
        clientYaw = yaw;
        clientPitch = pitch;
        clientMoveTicks = ticks;
    }

    private void interpolateClientPosition() {
        double fraction = 1.0D / clientMoveTicks--;
        setPosition(
            posX + (clientX - posX) * fraction,
            posY + (clientY - posY) * fraction,
            posZ + (clientZ - posZ) * fraction);
        setRotation(
            rotationYaw + MathHelper.wrapAngleTo180_float(clientYaw - rotationYaw) * (float) fraction,
            rotationPitch + (clientPitch - rotationPitch) * (float) fraction);
    }

    public EntityMaid getMaidPassenger() {
        EntityBroomSeat seat = getPassengerSeat();
        EntityMaid maid = seat == null ? null : seat.getMaid();
        return maid != null && (worldObj.isRemote || maid.ridingEntity == seat) ? maid : null;
    }

    private EntityBroomSeat getPassengerSeat() {
        Entity seat = worldObj.isRemote ? worldObj.getEntityByID(dataWatcher.getWatchableObjectInt(DATA_SEAT))
            : passengerSeat;
        return seat instanceof EntityBroomSeat entity && !entity.isDead ? entity : null;
    }

    private void tickPassenger() {
        EntityMaid passenger = getMaidPassenger();
        if (passenger != null && isOwnedMaid(passenger) && !passenger.isSitting() && !passenger.getLeashed()) {
            return;
        }
        if (passengerSeat != null) {
            clearPassengerSeat();
        }
        if (getOwner().isEmpty()) {
            return;
        }
        // Upstream allows the maid to board before the player.
        for (Object entry : worldObj.getEntitiesWithinAABB(EntityMaid.class, boundingBox.expand(0.5D, 0.1D, 0.5D))) {
            EntityMaid maid = (EntityMaid) entry;
            if (isOwnedMaid(maid) && maid.ridingEntity == null
                && maid.riddenByEntity == null
                && !maid.isSitting()
                && !maid.isSleeping()
                && !maid.getLeashed()
                && worldObj.getCollidingBoundingBoxes(this, boundingBox.addCoord(0, 1.0D, 0))
                    .isEmpty()) {
                EntityBroomSeat seat = new EntityBroomSeat(this, maid);
                if (worldObj.spawnEntityInWorld(seat)) {
                    passengerSeat = seat;
                    dataWatcher.updateObject(DATA_SEAT, seat.getEntityId());
                    maid.getNavigator()
                        .clearPathEntity();
                    maid.mountEntity(seat);
                }
                break;
            }
        }
    }

    private boolean isOwnedMaid(EntityMaid maid) {
        return maid.isEntityAlive() && maid.isTamed() && getOwner().equals(maid.func_152113_b());
    }

    private void clearPassengerSeat() {
        if (passengerSeat != null) {
            passengerSeat.setDead();
            passengerSeat = null;
            dataWatcher.updateObject(DATA_SEAT, -1);
        }
    }

    @Override
    public void setDead() {
        if (!worldObj.isRemote) {
            clearPassengerSeat();
            if (riddenByEntity != null) {
                riddenByEntity.mountEntity(null);
            }
        }
        super.setDead();
    }

    /**
     * PORT: upstream {@code PlayerBroomControl#travel}. WASD steer, mouse
     * pitch climbs/dives and jump rises. Vanilla 1.7.10 uses sneak to dismount. Velocity is interpolated
     * at 25% per tick and decays to 75% with no input.
     */
    private void updateFlight(EntityPlayer player) {
        float forwardInput = player.moveForward;
        float strafeInput = player.moveStrafing;
        boolean jump = player.isJumping;
        boolean hasInput = Math.abs(forwardInput) > INPUT_EPSILON || Math.abs(strafeInput) > INPUT_EPSILON || jump;

        if (hasInput) {
            float strafe = strafeInput * 0.2F;
            float vertical = 0.0F;
            if (jump) {
                vertical = 0.25F;
            } else if (forwardInput > INPUT_EPSILON) {
                vertical = -(player.rotationPitch - 10.0F) / 360.0F;
            }
            float forward = forwardInput > INPUT_EPSILON ? forwardInput * 0.375F : forwardInput * 0.2F;

            double playerSpeed = playerSpeed(player);
            double speed = Math.max(playerSpeed - 0.1D, 0.0D) * 2.5D + 0.1D;
            float yawRad = (float) (-this.rotationYaw * Math.PI / 180.0D);
            double cos = MathHelper.cos(yawRad);
            double sin = MathHelper.sin(yawRad);
            double targetX = (strafe * cos + forward * sin) * speed * 20.0D;
            double targetY = vertical * speed * 20.0D;
            double targetZ = (-strafe * sin + forward * cos) * speed * 20.0D;

            this.motionX += (targetX - this.motionX) * 0.25D;
            this.motionY += (targetY - this.motionY) * 0.25D;
            this.motionZ += (targetZ - this.motionZ) * 0.25D;
        } else {
            this.motionX *= 0.75D;
            this.motionY *= 0.75D;
            this.motionZ *= 0.75D;
        }

        // Same gentle hover bob as upstream.
        if (!this.onGround) {
            this.motionY += 0.003D * Math.sin(this.ticksExisted * Math.PI / 18.0D);
        }

    }

    /** PORT: upstream {@code travel} gravity branch for an unridden broom. */
    private void updateFalling() {
        if (!this.onGround) {
            this.motionY -= 0.04D;
        }
        this.motionX *= 0.9D;
        this.motionZ *= 0.9D;
        if (this.onGround) {
            this.motionY = 0.0D;
        }
    }

    private static double playerSpeed(EntityPlayer player) {
        IAttributeInstance attribute = player.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        return attribute == null ? 0.1D : attribute.getAttributeValue();
    }

    @Override
    public void updateRiderPosition() {
        EntityBroomSeat seat = getPassengerSeat();
        if (riddenByEntity != null) {
            positionPassenger(riddenByEntity, getMaidPassenger() == null ? 0.0D : 0.35D);
        }
        if (seat != null) {
            seat.updateRiderPosition();
        }
    }

    void positionPassenger(Entity passenger, double forward) {
        float yaw = rotationYaw * (float) Math.PI / 180.0F;
        passenger.setPosition(
            posX - MathHelper.sin(yaw) * forward,
            posY + getMountedYOffset() + passenger.getYOffset(),
            posZ + MathHelper.cos(yaw) * forward);
        passenger.fallDistance = 0.0F;
        if (passenger instanceof EntityMaid maid) {
            maid.rotationYaw = rotationYaw;
        }
    }

    @Override
    public double getMountedYOffset() {
        return 0.1D;
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        if (!player.isSneaking() && this.riddenByEntity == null && player.ridingEntity == null) {
            if (!this.worldObj.isRemote) {
                player.mountEntity(this);
            }
            return true;
        }
        return false;
    }

    @Override
    protected ItemStack createDrop() {
        return new ItemStack(ModItems.BROOM);
    }

    @Override
    protected boolean canRecover(EntityPlayer player) {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return this.riddenByEntity == null;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey(OWNER_TAG)) {
            setOwner(tag.getString(OWNER_TAG));
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString(OWNER_TAG, getOwner());
    }
}
