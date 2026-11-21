package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.block.Block;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code TaskTorch}. Places torches in dark spots around the
 * maid, consuming them from the main hand or backpack.
 */
public class EntityAIMaidPlaceTorch extends EntityAIBase {

    private static final int RADIUS = 8;
    private static final int DARKNESS = 8;
    private static final double REACH_SQ = 4.0D;

    private final EntityMaid maid;
    private int scanCooldown;
    private int targetX;
    private int targetY;
    private int targetZ;
    private boolean hasTarget;

    public EntityAIMaidPlaceTorch(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 20;
        if (!hasTorch()) {
            return false;
        }
        this.hasTarget = findSpot();
        return this.hasTarget;
    }

    @Override
    public boolean continueExecuting() {
        return this.hasTarget && this.maid.isWithinHomeDistance(this.targetX, this.targetY, this.targetZ)
            && hasTorch()
            && this.maid.worldObj.getBlock(this.targetX, this.targetY, this.targetZ)
                .isAir(this.maid.worldObj, this.targetX, this.targetY, this.targetZ);
    }

    @Override
    public void updateTask() {
        double dx = this.targetX + 0.5D - this.maid.posX;
        double dy = this.targetY + 0.5D - this.maid.posY;
        double dz = this.targetZ + 0.5D - this.maid.posZ;
        if (dx * dx + dy * dy + dz * dz > REACH_SQ) {
            this.maid.getNavigator()
                .tryMoveToXYZ(this.targetX + 0.5D, this.targetY, this.targetZ + 0.5D, EntityMaid.FOLLOW_SPEED);
            return;
        }
        if (consumeTorch()) {
            this.maid.worldObj.setBlock(this.targetX, this.targetY, this.targetZ, Blocks.torch, 0, 3);
        }
        this.hasTarget = false;
    }

    @Override
    public void resetTask() {
        this.hasTarget = false;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private boolean findSpot() {
        World world = this.maid.worldObj;
        int centerX = MathHelper.floor_double(this.maid.posX);
        int centerY = MathHelper.floor_double(this.maid.posY);
        int centerZ = MathHelper.floor_double(this.maid.posZ);
        for (int distance = 1; distance <= RADIUS; distance++) {
            for (int dx = -distance; dx <= distance; dx++) {
                for (int dz = -distance; dz <= distance; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != distance) {
                        continue;
                    }
                    for (int dy = -2; dy <= 2; dy++) {
                        int x = centerX + dx;
                        int y = centerY + dy;
                        int z = centerZ + dz;
                        if (!world.blockExists(x, y, z) || !world.isAirBlock(x, y, z)
                            || !this.maid.isWithinHomeDistance(x, y, z)) {
                            continue;
                        }
                        if (world.getBlockLightValue(x, y, z) >= DARKNESS) {
                            continue;
                        }
                        if (!World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)) {
                            continue;
                        }
                        Block below = world.getBlock(x, y - 1, z);
                        if (below == Blocks.torch || below == Blocks.fire) {
                            continue;
                        }
                        this.targetX = x;
                        this.targetY = y;
                        this.targetZ = z;
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean hasTorch() {
        Item torch = Item.getItemFromBlock(Blocks.torch);
        ItemStack main = this.maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        if (main != null && main.getItem() == torch) {
            return true;
        }
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == torch) {
                return true;
            }
        }
        return false;
    }

    private boolean consumeTorch() {
        Item torch = Item.getItemFromBlock(Blocks.torch);
        ItemStack main = this.maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        if (main != null && main.getItem() == torch) {
            this.maid.getMaidInventory()
                .decrStackSize(MaidInventory.MAIN_HAND, 1);
            return true;
        }
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == torch) {
                this.maid.getMaidInventory()
                    .decrStackSize(slot, 1);
                return true;
            }
        }
        return false;
    }
}
