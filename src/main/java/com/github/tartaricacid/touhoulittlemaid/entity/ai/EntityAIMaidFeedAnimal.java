package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// PORT: upstream MaidFeedAnimalTask / TaskFeedAnimal — verify path reachability before choosing a breeding target.
public class EntityAIMaidFeedAnimal extends EntityAIBase {

    private final EntityMaid maid;
    private EntityAnimal target;
    private PathEntity initialPath;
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
        return !(animal instanceof EntityMaid) && animal.isEntityAlive()
            && animal.getGrowingAge() == 0
            && !animal.isInLove()
            && maid.isWithinHome(animal)
            && maid.getEntitySenses()
                .canSee(animal)
            && foodSlot(animal) >= 0;
    }

    @Override
    public boolean shouldExecute() {
        if (--scanCooldown > 0 || !maid.isTamed()) {
            return false;
        }
        scanCooldown = 12 + maid.getRNG()
            .nextInt(12);
        List<EntityAnimal> animals = maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(List.of())
            .stream()
            .filter(maid.getEntitySenses()::canSee)
            .filter(EntityAnimal.class::isInstance)
            .filter(entity -> !(entity instanceof EntityMaid))
            .map(EntityAnimal.class::cast)
            .toList();
        int count = 0;
        for (EntityAnimal animal : animals) {
            if (animal.isEntityAlive() && maid.isWithinHome(animal)) {
                count++;
            }
        }
        culling = count >= GeneralConfig.feedAnimalMaxNumber - 2 && armed();
        if (!culling && count >= GeneralConfig.feedAnimalMaxNumber) {
            return false;
        }
        target = null;
        initialPath = null;
        double distance = Double.MAX_VALUE;
        for (EntityAnimal animal : animals) {
            if (!eligible(animal)) {
                continue;
            }
            double nextDistance = maid.getDistanceSqToEntity(animal);
            if (nextDistance >= distance || !maid.getEntitySenses()
                .canSee(animal)) {
                continue;
            }
            PathEntity path = nextDistance <= 4.0D ? null
                : maid.getNavigator()
                    .getPathToEntityLiving(animal);
            if (nextDistance <= 4.0D || pathEndsWithinFeedReach(path, animal)) {
                target = animal;
                initialPath = path;
                distance = nextDistance;
            }
        }
        targetTicks = 0;
        return target != null;
    }

    private boolean pathEndsWithinFeedReach(PathEntity path, EntityAnimal animal) {
        if (path == null || path.getCurrentPathLength() == 0 || path.getFinalPathPoint() == null) {
            return false;
        }
        Vec3 endPosition = path.getVectorFromIndex(maid, path.getCurrentPathLength() - 1);
        return animal.getDistanceSq(endPosition.xCoord, endPosition.yCoord, endPosition.zCoord) <= 4.0D;
    }

    @Override
    public void startExecuting() {
        if (initialPath != null) {
            maid.getNavigator()
                .setPath(initialPath, EntityMaid.TASK_SPEED);
        }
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
                .tryMoveToEntityLiving(target, EntityMaid.TASK_SPEED);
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
        initialPath = null;
        targetTicks = 0;
        maid.getNavigator()
            .clearPathEntity();
    }
}
