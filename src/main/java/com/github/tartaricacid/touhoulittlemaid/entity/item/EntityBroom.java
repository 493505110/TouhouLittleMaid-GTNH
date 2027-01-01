package com.github.tartaricacid.touhoulittlemaid.entity.item;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.entity.IBroomControl;
import com.github.tartaricacid.touhoulittlemaid.entity.item.control.BroomControlManager;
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

    private final List<IBroomControl> broomControls;
    private EntityBroomSeat passengerSeat;
    private int clientMoveTicks;
    private double clientX;
    private double clientY;
    private double clientZ;
    private int clientRotationTicks;
    private float clientYaw;
    private float clientPitch;

    public EntityBroom(World world) {
        super(world);
        setSize(1.375F, 0.5625F);
        broomControls = BroomControlManager.onBroomInit(this);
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
            if (clientRotationTicks > 0) {
                clientYaw = getVisualYaw(1.0F);
                clientPitch = getVisualPitch(1.0F);
                clientRotationTicks--;
            }
        } else if (!isDead) {
            tickPassenger();
            EntityMaid maid = getMaidPassenger();
            updateMovement(maid);
            if (maid != null && riddenByEntity instanceof EntityPlayer) {
                // Only a full broom uses the taller box during movement.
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
    public void setRotation(float yaw, float pitch) {
        super.setRotation(yaw, pitch);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int ticks) {
        if (ticks <= 0 || getDistanceSq(x, y, z) > 64.0D) {
            clientMoveTicks = 0;
            clientRotationTicks = 0;
            super.setPositionAndRotation2(x, y, z, yaw, pitch, ticks);
            return;
        }
        clientX = x;
        clientY = y;
        clientZ = z;
        clientMoveTicks = ticks;
        // Vanilla also reads these angles to fill in position-only packets.
        // Keep the last network angles here and smooth the visible rotation separately.
        if (yaw != rotationYaw || pitch != rotationPitch) {
            if (clientRotationTicks == 0) {
                clientYaw = rotationYaw;
                clientPitch = rotationPitch;
            }
            setRotation(yaw, pitch);
            clientRotationTicks = ticks;
        }
    }

    private void interpolateClientPosition() {
        double fraction = 1.0D / clientMoveTicks--;
        setPosition(
            posX + (clientX - posX) * fraction,
            posY + (clientY - posY) * fraction,
            posZ + (clientZ - posZ) * fraction);
    }

    public float getVisualYaw(float partialTicks) {
        return clientRotationTicks == 0 ? rotationYaw
            : clientYaw + MathHelper.wrapAngleTo180_float(rotationYaw - clientYaw) * partialTicks / clientRotationTicks;
    }

    public float getVisualPitch(float partialTicks) {
        return clientRotationTicks == 0 ? rotationPitch
            : clientPitch + (rotationPitch - clientPitch) * partialTicks / clientRotationTicks;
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
        for (Object entry : worldObj.getEntitiesWithinAABB(EntityMaid.class, boundingBox.addCoord(0.5D, 0.1D, 0.5D))) {
            EntityMaid maid = (EntityMaid) entry;
            if (isOwnedMaid(maid) && maid.ridingEntity == null
                && maid.riddenByEntity == null
                && !maid.isBoardingOnCooldown()
                && !maid.isSitting()
                && !maid.isSleeping()
                && !maid.getLeashed()) {
                // MaidMountEvent cancels the first candidate's ride, without trying the next maid.
                if (!maid.isRideable()) {
                    break;
                }
                EntityBroomSeat seat = new EntityBroomSeat(this, maid);
                if (worldObj.spawnEntityInWorld(seat)) {
                    maid.mountEntity(seat);
                    if (maid.ridingEntity != seat) {
                        seat.setDead();
                        break;
                    }
                    passengerSeat = seat;
                    dataWatcher.updateObject(DATA_SEAT, seat.getEntityId());
                    maid.getNavigator()
                        .clearPathEntity();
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

    // PORT: upstream EntityBroom#tickRidden and #travel execute on the server in 1.7.10.
    private void updateMovement(EntityMaid maid) {
        if (riddenByEntity instanceof EntityPlayer player) {
            fallDistance = 0.0F;
            if (!onGround) {
                motionY += 0.003D * Math.sin(ticksExisted * Math.PI / 18.0D);
            }
            if (maid != null) {
                findControl(player, maid).tickRot(player, maid);
                findControl(player, maid).travel(player, maid);
                return;
            }
            setRotation(player.rotationYaw, player.rotationPitch);
        }
        updateFalling();
    }

    private IBroomControl findControl(EntityPlayer player, EntityMaid maid) {
        for (IBroomControl control : broomControls) {
            if (control.inControl(player, maid)) {
                return control;
            }
        }
        throw new IllegalStateException("No default broom controller");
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
        float heading = getVisualYaw(0.0F);
        float yaw = heading * (float) Math.PI / 180.0F;
        passenger.setPosition(
            posX - MathHelper.sin(yaw) * forward,
            posY + getMountedYOffset() + passenger.getYOffset(),
            posZ + MathHelper.cos(yaw) * forward);
        passenger.fallDistance = 0.0F;
        if (passenger instanceof EntityMaid maid) {
            maid.rotationYaw = heading;
        }
    }

    @Override
    public double getMountedYOffset() {
        return 0.0D;
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        if (player.isSneaking() || this.ridingEntity != null || this.riddenByEntity instanceof EntityPlayer) {
            return interactNameTag(player);
        }
        if (!player.isSneaking() && this.riddenByEntity == null) {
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
    public AxisAlignedBB getBoundingBox() {
        // World#getCollidingBoundingBoxes uses this independently of ray picking.
        return isEntityAlive() ? boundingBox : null;
    }

    @Override
    public boolean canBeCollidedWith() {
        return isEntityAlive() && riddenByEntity == null;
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
