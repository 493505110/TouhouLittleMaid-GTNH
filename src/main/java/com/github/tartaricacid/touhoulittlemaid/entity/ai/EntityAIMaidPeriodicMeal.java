package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;

/** MIT. PORT: MaidCheckRateTask plus default Behavior lifecycle, driven once per active Brain tick. */
abstract class EntityAIMaidPeriodicMeal extends EntityAIBase {

    protected final EntityMaid maid;
    private final MaidMealType type;
    private int nextCheckTickCount;

    protected EntityAIMaidPeriodicMeal(EntityMaid maid, MaidMealType type) {
        this.maid = maid;
        this.type = type;
    }

    protected boolean isActivityActive() {
        return true;
    }

    protected abstract boolean canStartMeal();

    @Override
    public final boolean shouldExecute() {
        if (!isActivityActive()) return false;
        if (this.nextCheckTickCount > 0) {
            --this.nextCheckTickCount;
            return false;
        }
        this.nextCheckTickCount = 50 + this.maid.getRNG()
            .nextInt(50);
        return !this.maid.isSleeping() && this.maid.getTask()
            .enableEating(this.maid) && canStartMeal();
    }

    /** The native Brain starts and then stops these default Behaviors in the same Brain tick. */
    public final void tickOnce() {
        if (shouldExecute()) {
            startExecuting();
            resetTask();
        }
    }

    @Override
    public final void startExecuting() {
        // Behavior.tryStart samples the fixed default duration using the world's RNG before start.
        // It still consumes one nextInt(1), even though canStillUse=false ends the behavior this tick.
        this.maid.worldObj.rand.nextInt(1);
        MaidInventory inventory = this.maid.getMaidInventory();
        for (int hand = MaidInventory.MAIN_HAND; hand <= MaidInventory.OFF_HAND; hand++) {
            ItemStack held = this.maid.getItemInHand(hand);
            IMaidMeal rule = MaidMealManager.findMeal(this.type, this.maid, held, hand);
            if (rule != null) {
                this.maid.startMeal(rule, held, hand);
                return;
            }
        }
        int hand = MaidInventory.OFF_HAND;
        for (int candidate = MaidInventory.MAIN_HAND; candidate <= MaidInventory.OFF_HAND; candidate++) {
            ItemStack held = this.maid.getItemInHand(candidate);
            if (held == null || held.stackSize <= 0) {
                hand = candidate;
                break;
            }
        }
        ItemStack previous = this.maid.getItemInHand(hand);
        // Upstream requests default food first, then searches every registered meal rule in slot order.
        inventory.findBackpackItemOrRequest(stack -> MaidMealManager.isDefaultMeal(this.type, stack));
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getAvailableMaxIndex(); slot++) {
            ItemStack stored = inventory.getStackInSlot(slot);
            if (MaidMealManager.findMeal(this.type, this.maid, stored, hand) == null) continue;
            ItemStack borrowed = inventory.decrStackSize(slot, stored.stackSize);
            ItemStack remembered = previous == null ? null : previous.copy();
            inventory.setInventorySlotContents(hand, borrowed);
            ItemStack meal;
            if (this.type == MaidMealType.HEAL_MEAL) {
                // MaidHealSelfTask reads the hand before memoryHandItemStack; WORK reads after it.
                meal = this.maid.getItemInHand(hand);
                this.maid.memoryHandItemStack(remembered);
            } else {
                this.maid.memoryHandItemStack(remembered);
                meal = this.maid.getItemInHand(hand);
            }
            IMaidMeal rule = MaidMealManager.findMeal(this.type, this.maid, meal, hand);
            if (rule != null) this.maid.startMeal(rule, meal, hand);
            return;
        }
    }

    @Override
    public final boolean continueExecuting() {
        return false;
    }

    @Override
    public final void resetTask() {
        // Behavior.stop is empty. Use state and hidden-hand ownership continue independently.
    }
}
