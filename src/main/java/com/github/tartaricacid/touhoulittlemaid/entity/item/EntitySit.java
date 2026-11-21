package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code entity/item/EntitySit}. The 1.20 entity uses
 * {@code Activity} to decide whether a maid may keep sitting; 1.7.10 has no
 * Brain activities (see {@code MaidSchedule}), so the only remaining rule is
 * "no passenger for 10 ticks -&gt; vanish". The joy's favour point is granted
 * once per sit instead of on the upstream 20 minute cooldown.
 */
public class EntitySit extends Entity {

    private static final int DATA_SIT_TYPE = 20;
    private static final String SIT_TYPE_NBT = "SitJoyType";
    private static final String BLOCK_POS_NBT = "AssociatedBlockPos";
    /** Upstream {@code Type} joy point. */
    private static final int FAVOR_POINT = 2;

    private int passengerTick;
    private boolean favorAwarded;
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
        this.passengerTick = 0;
        if (this.riddenByEntity instanceof EntityMaid) {
            tickMaid((EntityMaid) this.riddenByEntity);
        }
    }

    private void tickMaid(EntityMaid maid) {
        maid.rotationYaw = this.rotationYaw;
        maid.rotationYawHead = this.rotationYaw;
        if (!this.favorAwarded) {
            this.favorAwarded = true;
            maid.setFavorability(maid.getFavorability() + FAVOR_POINT);
        }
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
