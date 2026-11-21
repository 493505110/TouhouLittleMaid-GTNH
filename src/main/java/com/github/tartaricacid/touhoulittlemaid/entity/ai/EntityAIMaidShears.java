package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code TaskShears}. Walks to an unsheared sheep and shears
 * it with shears from the main hand or backpack.
 */
public class EntityAIMaidShears extends EntityAIBase {

    private static final double SEARCH_RADIUS = 8.0D;
    private static final double REACH_SQ = 6.25D;

    private final EntityMaid maid;
    private EntitySheep target;
    private int scanCooldown;

    public EntityAIMaidShears(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 10;
        if (findShears() == null) {
            return false;
        }
        this.target = findSheep();
        return this.target != null;
    }

    @Override
    public boolean continueExecuting() {
        return this.target != null && this.maid.isWithinHome(this.target)
            && this.target.isEntityAlive()
            && !this.target.getSheared()
            && this.maid.getDistanceSqToEntity(this.target) <= 24.0D * 24.0D;
    }

    @Override
    public void updateTask() {
        if (this.target == null) {
            return;
        }
        if (this.maid.getDistanceSqToEntity(this.target) > REACH_SQ) {
            this.maid.getNavigator()
                .tryMoveToEntityLiving(this.target, EntityMaid.FOLLOW_SPEED);
            return;
        }
        ItemStack shears = findShears();
        if (shears == null) {
            return;
        }
        int x = MathHelper.floor_double(this.target.posX);
        int y = MathHelper.floor_double(this.target.posY);
        int z = MathHelper.floor_double(this.target.posZ);
        List<ItemStack> drops = this.target.onSheared(shears, this.maid.worldObj, x, y, z, 0);
        for (ItemStack drop : drops) {
            ItemStack remaining = this.maid.getMaidInventory()
                .addItemStackToInventory(drop);
            if (remaining != null) {
                this.target.entityDropItem(remaining, 0.5F);
            }
        }
        shears.damageItem(1, this.maid);
        if (shears.stackSize <= 0) {
            clearShears();
        }
        this.target = null;
    }

    @Override
    public void resetTask() {
        this.target = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private EntitySheep findSheep() {
        List<EntitySheep> sheep = this.maid.worldObj
            .getEntitiesWithinAABB(EntitySheep.class, this.maid.boundingBox.expand(SEARCH_RADIUS, 4.0D, SEARCH_RADIUS));
        EntitySheep best = null;
        double bestDistanceSq = Double.MAX_VALUE;
        for (EntitySheep candidate : sheep) {
            if (candidate.isDead || candidate.getSheared() || !this.maid.isWithinHome(candidate)) {
                continue;
            }
            double distanceSq = this.maid.getDistanceSqToEntity(candidate);
            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                best = candidate;
            }
        }
        return best;
    }

    private ItemStack findShears() {
        ItemStack main = this.maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        if (main != null && main.getItem() instanceof ItemShears) {
            return main;
        }
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() instanceof ItemShears) {
                return stack;
            }
        }
        return null;
    }

    private void clearShears() {
        ItemStack main = this.maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        if (main != null && main.getItem() instanceof ItemShears && main.stackSize <= 0) {
            this.maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        }
    }
}
