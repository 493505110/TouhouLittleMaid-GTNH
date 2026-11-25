package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/** PORT: upstream MaidHealSelfTask and MaidWorkMealTask — timed food use on either hand. */
public class EntityAIMaidHealSelf extends EntityAIBase {

    private final EntityMaid maid;
    private int nextFoodCheck;
    private final MaidItemUse itemUse;
    private int foodSlot = -1;
    private boolean workMeal;

    public EntityAIMaidHealSelf(EntityMaid maid) {
        this.maid = maid;
        this.itemUse = new MaidItemUse(maid);
        setMutexBits(2);
    }

    @Override
    public boolean shouldExecute() {
        if (this.maid.ticksExisted - this.nextFoodCheck < 0) {
            return false;
        }
        this.nextFoodCheck = this.maid.ticksExisted + 50;
        if (!this.maid.isTamed() || !this.maid.isEntityAlive()
            || this.maid.isSleeping()
            || this.maid.isUsingItem()
            || !this.maid.getTask()
                .enableEating(this.maid)) {
            return false;
        }
        MaidInventory inventory = this.maid.getMaidInventory();
        if (this.maid.getMaxHealth() - this.maid.getHealth() >= 2.0F) {
            this.foodSlot = inventory.findItemOrRequest(
                stack -> isFood(stack) && !GeneralConfig.matchesMealBlacklist(
                    stack,
                    GeneralConfig.maidHealMealsBlockList,
                    GeneralConfig.maidHealMealsBlockListRegex));
            if (this.foodSlot >= 0) {
                this.workMeal = false;
                return true;
            }
        }
        if (!canEatAtWork() || !this.maid.canTakeWorkMeal()) {
            return false;
        }
        this.foodSlot = inventory.findItemOrRequest(
            stack -> isFood(stack) && !GeneralConfig.matchesMealBlacklist(
                stack,
                GeneralConfig.maidWorkMealsBlockList,
                GeneralConfig.maidWorkMealsBlockListRegex));
        this.workMeal = this.foodSlot >= 0;
        return this.workMeal;
    }

    @Override
    public void startExecuting() {
        this.maid.getNavigator()
            .clearPathEntity();
        this.itemUse.start(this.foodSlot, this.workMeal ? MaidMealType.WORK_MEAL : MaidMealType.HEAL_MEAL);
    }

    @Override
    public boolean continueExecuting() {
        return this.maid.isEntityAlive() && !this.maid.isSleeping()
            && this.itemUse.isActive()
            && this.maid.getTask()
                .enableEating(this.maid)
            && (!this.workMeal || canEatAtWork());
    }

    @Override
    public void resetTask() {
        this.itemUse.reset();
        this.foodSlot = -1;
        this.workMeal = false;
    }

    private boolean canEatAtWork() {
        MaidActivity activity = this.maid.getBrain()
            .getActivity();
        return activity == MaidActivity.WORK || activity == MaidActivity.RIDE_WORK;
    }

    private static boolean isFood(ItemStack stack) {
        return stack.getItem() instanceof ItemFood food && food.func_150905_g(stack) > 0;
    }
}
