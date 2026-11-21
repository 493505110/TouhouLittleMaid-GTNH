package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

/**
 * PORT: upstream {@code entity/item/EntityBroom} plus
 * {@code entity/item/control/PlayerBroomControl}. The 1.20 broom supports two
 * passengers (player + maid) through the passenger list; 1.7.10 entities only
 * have a single {@code riddenByEntity}, so the port supports the player rider
 * only and the maid co-pilot is recorded as a downgrade.
 *
 * <p>
 * On 1.7.10 the rider's strafe/forward/jump/sneak inputs already reach the
 * server every tick through {@code C0CPacketInput} while riding, so the broom
 * reads them directly from the rider instead of needing a custom packet.
 * </p>
 */
public class EntityBroom extends Entity {

    private static final int DATA_OWNER = 20;
    private static final String OWNER_TAG = "OwnerUUID";

    private static final float INPUT_EPSILON = 1e-4F;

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
        this.dataWatcher.addObject(DATA_OWNER, "");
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
        if (this.riddenByEntity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) this.riddenByEntity;
            // Shift + jump dismounts; shift alone is the descend key.
            if (player.isSneaking() && player.isJumping) {
                if (!this.worldObj.isRemote) {
                    player.mountEntity(null);
                }
            } else {
                updateFlight(player);
            }
            this.fallDistance = 0.0F;
        } else {
            if (this.riddenByEntity != null) {
                this.riddenByEntity.mountEntity(null);
            }
            updateFalling();
        }
        this.moveEntity(this.motionX, this.motionY, this.motionZ);
        if (this.riddenByEntity != null) {
            this.updateRiderPosition();
        }
    }

    /**
     * PORT: upstream {@code PlayerBroomControl#travel}. WASD steer, mouse
     * pitch climbs/dives, jump rises, sneak descends. Velocity is interpolated
     * at 25% per tick and decays to 75% with no input.
     */
    private void updateFlight(EntityPlayer player) {
        float forwardInput = player.moveForward;
        float strafeInput = player.moveStrafing;
        boolean jump = player.isJumping;
        boolean sneak = player.isSneaking();
        boolean hasInput = Math.abs(forwardInput) > INPUT_EPSILON || Math.abs(strafeInput) > INPUT_EPSILON
            || jump
            || sneak;

        if (hasInput) {
            float strafe = strafeInput * 0.2F;
            float vertical = 0.0F;
            if (jump) {
                vertical = 0.25F;
            } else if (sneak) {
                vertical = -0.2F;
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

        this.rotationYaw = player.rotationYaw;
        this.rotationPitch = player.rotationPitch;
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
        if (this.riddenByEntity != null) {
            this.riddenByEntity
                .setPosition(this.posX, this.posY + getMountedYOffset() + this.riddenByEntity.getYOffset(), this.posZ);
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
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (this.worldObj.isRemote || this.riddenByEntity != null) {
            return false;
        }
        Entity attacker = source.getEntity();
        if (attacker instanceof EntityPlayer) {
            entityDropItem(new ItemStack(ModItems.BROOM), 0.0F);
            setDead();
            return true;
        }
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return this.riddenByEntity == null;
    }

    @Override
    public boolean canBePushed() {
        return this.riddenByEntity == null;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        if (tag.hasKey(OWNER_TAG)) {
            setOwner(tag.getString(OWNER_TAG));
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setString(OWNER_TAG, getOwner());
    }
}
