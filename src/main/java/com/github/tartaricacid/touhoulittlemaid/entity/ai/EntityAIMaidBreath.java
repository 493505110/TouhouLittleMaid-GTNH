package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.block.material.Material;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream MaidBreathAirTask / MaidBreathAirStopTask. 1.7.10 has no aquatic node evaluator.
public final class EntityAIMaidBreath extends EntityAIBase {

    private static final int LOW_AIR = 100;
    private static final int COLUMN_HEIGHT = 16;
    private static final int COLUMN_RANGE = 2;

    private final EntityMaid maid;
    private final MaidItemUse itemUse;
    private int potionSlot;
    private int recheckTicks;
    private Vec3 surfaceColumn;

    public EntityAIMaidBreath(EntityMaid maid) {
        this.maid = maid;
        this.itemUse = new MaidItemUse(maid);
        setMutexBits(7);
    }

    @Override
    public boolean shouldExecute() {
        if (maid.getAir() >= LOW_AIR || !isAtRisk() || maid.isUsingItem() || maid.isSleeping()) {
            return false;
        }
        potionSlot = maid.getMaidInventory()
            .findItem(EntityAIMaidBreath::isBreathingPotion);
        return potionSlot >= 0 || canSurface();
    }

    @Override
    public void startExecuting() {
        maid.getNavigator()
            .clearPathEntity();
        recheckTicks = 0;
        if (potionSlot >= 0) {
            itemUse.start(potionSlot, false);
        }
    }

    @Override
    public boolean continueExecuting() {
        return itemUse.isActive() ? maid.isEntityAlive() && !maid.isSleeping() : isAtRisk() && canSurface();
    }

    @Override
    public void updateTask() {
        // Surface while drinking if possible, in case air runs out first.
        if (!canSurface() || !isAtRisk()) {
            return;
        }
        if (--recheckTicks <= 0) {
            surfaceColumn = findSurfaceColumn();
            recheckTicks = 10;
        }
        if (surfaceColumn != null) {
            double dx = surfaceColumn.xCoord - maid.posX;
            double dz = surfaceColumn.zCoord - maid.posZ;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > 0.3D) {
                maid.motionX = dx * 0.16D / distance;
                maid.motionZ = dz * 0.16D / distance;
                maid.motionY = Math.max(0, maid.motionY);
                return;
            }
        }
        maid.motionY = Math.max(0.18D, maid.motionY);
    }

    @Override
    public void resetTask() {
        itemUse.reset();
        surfaceColumn = null;
    }

    private boolean isAtRisk() {
        return maid.isEntityAlive() && maid.isInsideOfMaterial(Material.water)
            && !maid.canBreatheUnderwater()
            && !maid.isPotionActive(Potion.waterBreathing.id)
            && maid.getBaubleInventory()
                .findEquipped(ModItems.DROWN_PROTECT_BAUBLE) < 0;
    }

    private boolean canSurface() {
        return !maid.isSitting() && maid.ridingEntity == null && !maid.isSleeping() && !maid.getLeashed();
    }

    private static boolean isBreathingPotion(ItemStack stack) {
        if (!(stack.getItem() instanceof ItemPotion potion) || ItemPotion.isSplash(stack.getItemDamage())) {
            return false;
        }
        var effects = potion.getEffects(stack);
        return effects != null && effects.stream()
            .anyMatch(effect -> effect.getPotionID() == Potion.waterBreathing.id);
    }

    private Vec3 findSurfaceColumn() {
        World world = maid.worldObj;
        int centerX = MathHelper.floor_double(maid.posX);
        int centerY = MathHelper.floor_double(maid.posY + maid.getEyeHeight());
        int centerZ = MathHelper.floor_double(maid.posZ);
        double closest = Double.MAX_VALUE;
        Vec3 best = null;
        for (int x = centerX - COLUMN_RANGE; x <= centerX + COLUMN_RANGE; x++) {
            for (int z = centerZ - COLUMN_RANGE; z <= centerZ + COLUMN_RANGE; z++) {
                double dx = x + 0.5D - maid.posX;
                double dz = z + 0.5D - maid.posZ;
                double distance = dx * dx + dz * dz;
                if (distance < closest && hasSurface(world, x, centerY, z)
                    && world.getCollidingBoundingBoxes(maid, maid.boundingBox.addCoord(dx, 0, dz))
                        .isEmpty()) {
                    closest = distance;
                    best = Vec3.createVectorHelper(x + 0.5D, centerY, z + 0.5D);
                }
            }
        }
        return best;
    }

    private static boolean hasSurface(World world, int x, int baseY, int z) {
        if (!world.blockExists(x, baseY, z)) {
            return false;
        }
        for (int y = baseY; y <= baseY + COLUMN_HEIGHT && y < world.getActualHeight(); y++) {
            if (world.getBlock(x, y, z)
                .getMaterial() != Material.water) {
                return world.isAirBlock(x, y, z);
            }
        }
        return false;
    }
}
