package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// PORT: upstream MaidFeedAnimalTask / TaskFeedAnimal — isBreedingItem and func_146082_f are the 1.7.10 APIs.
public class EntityAIMaidFeedAnimal extends EntityAIBase {

    private final EntityMaid maid;
    private EntityAnimal target;
    private int scanCooldown;
    private int actionCooldown;
    private int targetTicks;
    private boolean culling;

    public EntityAIMaidFeedAnimal(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    private int foodSlot(EntityAnimal animal) {
        MaidInventory inventory = maid.getMaidInventory();
        for (int i = 0; i < maid.getAvailableBackpackIndex(); i++) {
            if (i >= MaidInventory.HEAD && i < MaidInventory.EQUIPMENT_SLOTS) {
                continue;
            }
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null && stack.stackSize > 0 && animal.isBreedingItem(stack)) {
                return i;
            }
        }
        return -1;
    }

    private boolean armed() {
        ItemStack held = maid.getHeldItem();
        return held != null && held.getAttributeModifiers()
            .containsKey("generic.attackDamage");
    }

    private boolean eligible(EntityAnimal animal) {
        return animal != maid && animal.isEntityAlive()
            && animal.getGrowingAge() == 0
            && !animal.isInLove()
            && maid.isWithinHome(animal)
            && foodSlot(animal) >= 0;
    }

    @Override
    public boolean shouldExecute() {
        if (--scanCooldown > 0 || !maid.isTamed()) {
            return false;
        }
        scanCooldown = 12;
        List<EntityAnimal> animals = maid.worldObj.getEntitiesWithinAABB(
            EntityAnimal.class,
            maid.boundingBox.expand(GeneralConfig.maidNonHomeRange, 4, GeneralConfig.maidNonHomeRange));
        int count = 0;
        for (EntityAnimal animal : animals) {
            if (animal != maid && animal.isEntityAlive() && maid.isWithinHome(animal)) {
                count++;
            }
        }
        culling = count >= GeneralConfig.feedAnimalMaxNumber - 2 && armed();
        if (!culling && count >= GeneralConfig.feedAnimalMaxNumber) {
            return false;
        }
        target = null;
        double distance = Double.MAX_VALUE;
        for (EntityAnimal animal : animals) {
            if (!eligible(animal) || (culling && animal instanceof EntityTameable)) {
                continue;
            }
            double nextDistance = maid.getDistanceSqToEntity(animal);
            if (nextDistance < distance && maid.getEntitySenses()
                .canSee(animal)) {
                target = animal;
                distance = nextDistance;
            }
        }
        targetTicks = 0;
        return target != null;
    }

    @Override
    public boolean continueExecuting() {
        return target != null && eligible(target)
            && ++targetTicks < 300
            && maid.getDistanceSqToEntity(target) < 24 * 24
            && (!culling || armed());
    }

    @Override
    public void updateTask() {
        maid.getLookHelper()
            .setLookPositionWithEntity(target, 10.0F, maid.getVerticalFaceSpeed());
        if (maid.getDistanceSqToEntity(target) > 4.0D) {
            maid.getNavigator()
                .tryMoveToEntityLiving(target, EntityMaid.FOLLOW_SPEED);
            return;
        }
        maid.getNavigator()
            .clearPathEntity();
        if (!maid.getEntitySenses()
            .canSee(target) || --actionCooldown > 0) {
            return;
        }
        if (culling) {
            maid.attackEntityAsMob(target);
            actionCooldown = 20;
        } else {
            int slot = foodSlot(target);
            if (slot < 0) {
                return;
            }
            maid.getMaidInventory()
                .decrStackSize(slot, 1);
            target.func_146082_f(null);
        }
        maid.swingItem();
    }

    @Override
    public void resetTask() {
        target = null;
        targetTicks = 0;
        maid.getNavigator()
            .clearPathEntity();
    }
}
