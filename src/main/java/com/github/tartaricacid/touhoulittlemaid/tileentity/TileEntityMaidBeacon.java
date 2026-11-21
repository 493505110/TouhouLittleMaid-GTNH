package com.github.tartaricacid.touhoulittlemaid.tileentity;

import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code TileEntityMaidBeacon}. Every 80 ticks it spends
 * stored power on a potion effect for nearby maids and absorbs nearby power
 * points. The storage/cost defaults mirror upstream {@code MiscConfig}.
 */
public class TileEntityMaidBeacon extends TileEntity {

    public static final String POTION_INDEX_TAG = "PotionIndex";
    public static final String STORAGE_POWER_TAG = "StoragePower";
    public static final String OVERFLOW_DELETE_TAG = "OverflowDelete";

    // Upstream MiscConfig defaults: cost 0.9/hour, storage 100, absorb range 6.
    public static final float EFFECT_COST = 0.9F / 900.0F;
    public static final float MAX_STORAGE = 100.0F;
    public static final int ABSORB_RANGE = 6;
    private static final int EFFECT_RANGE = 8;

    private static final int[] EFFECTS = { Potion.moveSpeed.id, Potion.fireResistance.id, Potion.damageBoost.id,
        Potion.resistance.id, Potion.regeneration.id };

    private int potionIndex = -1;
    private float storagePower;
    private boolean overflowDelete;
    private int tickCounter;

    @Override
    public void updateEntity() {
        if (this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        if (++this.tickCounter % 80 != 0) {
            return;
        }
        if (this.potionIndex >= 0 && this.potionIndex < EFFECTS.length && this.storagePower >= EFFECT_COST) {
            this.storagePower -= EFFECT_COST;
            applyEffect(EFFECTS[this.potionIndex]);
            markDirty();
        }
        absorbPowerPoints();
    }

    private void applyEffect(int potionId) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            this.xCoord - EFFECT_RANGE,
            this.yCoord - EFFECT_RANGE,
            this.zCoord - EFFECT_RANGE,
            this.xCoord + EFFECT_RANGE + 1,
            this.yCoord + EFFECT_RANGE + 1,
            this.zCoord + EFFECT_RANGE + 1);
        List<EntityMaid> maids = this.worldObj.getEntitiesWithinAABB(EntityMaid.class, box);
        for (EntityMaid maid : maids) {
            if (maid.isEntityAlive()) {
                maid.addPotionEffect(new PotionEffect(potionId, 100, 1, true));
            }
        }
    }

    private void absorbPowerPoints() {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            this.xCoord - ABSORB_RANGE,
            this.yCoord - ABSORB_RANGE,
            this.zCoord - ABSORB_RANGE,
            this.xCoord + ABSORB_RANGE + 1,
            this.yCoord + ABSORB_RANGE + 1,
            this.zCoord + ABSORB_RANGE + 1);
        List<EntityPowerPoint> points = this.worldObj.getEntitiesWithinAABB(EntityPowerPoint.class, box);
        for (EntityPowerPoint powerPoint : points) {
            float add = powerPoint.getValue() / 100.0F;
            if (this.storagePower + add <= MAX_STORAGE) {
                this.storagePower += add;
                powerPoint.setDead();
                markDirty();
            } else if (this.overflowDelete) {
                powerPoint.setDead();
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger(POTION_INDEX_TAG, this.potionIndex);
        compound.setFloat(STORAGE_POWER_TAG, this.storagePower);
        compound.setBoolean(OVERFLOW_DELETE_TAG, this.overflowDelete);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        setPotionIndex(compound.hasKey(POTION_INDEX_TAG) ? compound.getInteger(POTION_INDEX_TAG) : -1);
        setStoragePower(compound.getFloat(STORAGE_POWER_TAG));
        this.overflowDelete = compound.getBoolean(OVERFLOW_DELETE_TAG);
    }

    public int getPotionIndex() {
        return this.potionIndex;
    }

    public void setPotionIndex(int potionIndex) {
        this.potionIndex = Math.max(-1, Math.min(4, potionIndex));
        markDirty();
    }

    public float getStoragePower() {
        return this.storagePower;
    }

    public void setStoragePower(float storagePower) {
        this.storagePower = Float.isFinite(storagePower) ? Math.max(0.0F, Math.min(storagePower, MAX_STORAGE)) : 0.0F;
        markDirty();
    }

    public boolean isOverflowDelete() {
        return this.overflowDelete;
    }

    public void setOverflowDelete(boolean overflowDelete) {
        this.overflowDelete = overflowDelete;
        markDirty();
    }
}
