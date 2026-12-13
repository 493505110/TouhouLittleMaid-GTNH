package com.github.tartaricacid.touhoulittlemaid.tileentity;

import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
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

    private static final int EFFECT_RANGE = 8;

    private static final int[] EFFECTS = { Potion.moveSpeed.id, Potion.fireResistance.id, Potion.damageBoost.id,
        Potion.resistance.id, Potion.regeneration.id };

    private int potionIndex = -1;
    private float storagePower;
    private boolean overflowDelete;

    @Override
    public void updateEntity() {
        if (this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        if (this.worldObj.getTotalWorldTime() % 80 != 0) {
            return;
        }
        float effectCost = getEffectCost();
        if (this.potionIndex >= 0 && this.potionIndex < EFFECTS.length && this.storagePower >= effectCost) {
            this.storagePower -= effectCost;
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
        int range = GeneralConfig.shrineLampMaxRange;
        AxisAlignedBB box = AxisAlignedBB
            .getBoundingBox(this.xCoord, this.yCoord, this.zCoord, this.xCoord + 1, this.yCoord + 1, this.zCoord + 1)
            .expand(range, range, range);
        List<EntityPowerPoint> points = this.worldObj.getEntitiesWithinAABB(EntityPowerPoint.class, box);
        for (EntityPowerPoint powerPoint : points) {
            if (powerPoint.isDead) {
                continue;
            }
            float add = powerPoint.getValue() / 100.0F;
            if (this.storagePower + add <= getMaxStorage()) {
                setStoragePower(this.storagePower + add);
                absorb(powerPoint);
            } else if (this.overflowDelete) {
                absorb(powerPoint);
            }
        }
    }

    private void absorb(EntityPowerPoint point) {
        point.setDead();
        if (this.worldObj instanceof WorldServer server) {
            server.func_147487_a("cloud", point.posX, point.posY + 0.125D, point.posZ, 5, 0.5D, 0.5D, 0.5D, 0.02D);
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
        restoreStoragePower(compound.getFloat(STORAGE_POWER_TAG));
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
        // A lower capacity applies to future deposits without deleting power from existing lamps.
        float limit = Math.max(this.storagePower, getMaxStorage());
        this.storagePower = Float.isFinite(storagePower) ? Math.max(0.0F, Math.min(storagePower, limit)) : 0.0F;
        markDirty();
    }

    /** PORT: upstream loadData restores old power even when the configured capacity has since decreased. */
    public void restoreStoragePower(float storagePower) {
        this.storagePower = Float.isFinite(storagePower) ? Math.max(0.0F, storagePower) : 0.0F;
        markDirty();
    }

    public float getMaxStorage() {
        return (float) GeneralConfig.shrineLampMaxStorage;
    }

    public float getEffectCost() {
        return (float) (GeneralConfig.shrineLampEffectCost / 900.0D);
    }

    public boolean isOverflowDelete() {
        return this.overflowDelete;
    }

    public void setOverflowDelete(boolean overflowDelete) {
        this.overflowDelete = overflowDelete;
        markDirty();
    }
}
