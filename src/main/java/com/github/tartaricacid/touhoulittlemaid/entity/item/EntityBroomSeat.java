package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream EntityBroom#positionRider — a second vanilla mount supplies the maid rider in 1.7.10.
public final class EntityBroomSeat extends Entity {

    private static final int DATA_BROOM = 20;
    private static final int DATA_MAID = 21;

    public EntityBroomSeat(World world) {
        super(world);
        setSize(0.01F, 0.01F);
        noClip = true;
    }

    EntityBroomSeat(EntityBroom broom, EntityMaid maid) {
        this(broom.worldObj);
        dataWatcher.updateObject(DATA_BROOM, broom.getEntityId());
        dataWatcher.updateObject(DATA_MAID, maid.getEntityId());
        setPosition(broom.posX, broom.posY, broom.posZ);
    }

    @Override
    protected void entityInit() {
        dataWatcher.addObject(DATA_BROOM, -1);
        dataWatcher.addObject(DATA_MAID, -1);
    }

    public EntityBroom getBroom() {
        Entity broom = worldObj.getEntityByID(dataWatcher.getWatchableObjectInt(DATA_BROOM));
        return broom instanceof EntityBroom entity && !entity.isDead ? entity : null;
    }

    EntityMaid getMaid() {
        Entity maid = worldObj.getEntityByID(dataWatcher.getWatchableObjectInt(DATA_MAID));
        return maid instanceof EntityMaid entity && entity.isEntityAlive() ? entity : null;
    }

    @Override
    public void onUpdate() {
        EntityBroom broom = getBroom();
        EntityMaid maid = getMaid();
        if (worldObj.isRemote) {
            // A tracking client can receive the maid before the seat. Its initial vanilla attach is then lost.
            if (!isDead && broom != null && maid != null && maid.ridingEntity == null) {
                maid.mountEntity(this);
            }
        } else if (broom == null || maid == null || maid.ridingEntity != this) {
            setDead();
            return;
        }
        updateRiderPosition();
    }

    @Override
    public void updateRiderPosition() {
        EntityBroom broom = getBroom();
        if (broom != null) {
            setPosition(broom.posX, broom.posY, broom.posZ);
            if (riddenByEntity instanceof EntityMaid maid && maid == getMaid()) {
                broom.positionPassenger(maid, broom.riddenByEntity == null ? -0.5D : -0.35D);
            }
        }
    }

    @Override
    public void setDead() {
        if (riddenByEntity != null && riddenByEntity.ridingEntity == this) {
            riddenByEntity.mountEntity(null);
        }
        super.setDead();
    }

    // The maid and the broom save independently. A loaded broom recreates its nearby seat on demand.
    @Override
    public boolean writeMountToNBT(NBTTagCompound tag) {
        return false;
    }

    @Override
    public boolean writeToNBTOptional(NBTTagCompound tag) {
        return false;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {}

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {}
}
