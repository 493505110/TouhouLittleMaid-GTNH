package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code TaskFeedOwner}. The maid can feed a hungry or low-health
 * owner and use milk to clear harmful effects. Vanilla eating hooks preserve
 * item containers and effects.
 */
public class EntityAIMaidFeedOwner extends EntityAIBase {

    private static final double REACH_SQ = 6.25D;

    private final EntityMaid maid;
    private EntityPlayer owner;
    private int scanCooldown;

    public EntityAIMaidFeedOwner(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        EntityLivingBase ownerBase = this.maid.getOwner();
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 20;
        if (!(ownerBase instanceof EntityPlayer) || !ownerBase.isEntityAlive()
            || ownerBase.dimension != this.maid.dimension
            || !this.maid.isWithinHome(ownerBase)) {
            return false;
        }
        this.owner = (EntityPlayer) ownerBase;
        if (!needsFood(this.owner)) {
            return false;
        }
        return findFoodSlot(this.owner) >= 0;
    }

    @Override
    public boolean continueExecuting() {
        return this.owner != null && this.maid.isWithinHome(this.owner)
            && this.owner.isEntityAlive()
            && needsFood(this.owner)
            && this.maid.getDistanceSqToEntity(this.owner) <= 16.0D * 16.0D;
    }

    @Override
    public void updateTask() {
        if (this.owner == null) {
            return;
        }
        if (this.maid.getDistanceSqToEntity(this.owner) > REACH_SQ) {
            this.maid.getNavigator()
                .tryMoveToEntityLiving(this.owner, EntityMaid.FOLLOW_SPEED);
            return;
        }
        feed();
    }

    @Override
    public void resetTask() {
        this.owner = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private void feed() {
        int slot = findFoodSlot(this.owner);
        if (slot < 0) {
            return;
        }
        ItemStack food = this.maid.getMaidInventory()
            .getStackInSlot(slot);
        if (food == null || !isUsefulFood(food, this.owner)) {
            return;
        }
        this.maid.swingHand(slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND);
        ItemStack result = food.getItem()
            .onEaten(food, this.maid.worldObj, this.owner);
        this.maid.getMaidInventory()
            .setInventorySlotContents(slot, result == null || result.stackSize <= 0 ? null : result);
    }

    private boolean needsFood(EntityPlayer player) {
        return player.getFoodStats()
            .needFood() || player.getHealth() * 2.0F < player.getMaxHealth()
            || hasHarmfulEffect(player);
    }

    private int findFoodSlot(EntityPlayer player) {
        int regularFoodSlot = -1;
        for (int slot = 0; slot < this.maid.getAvailableBackpackIndex(); slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (!isUsefulFood(stack, player)) {
                continue;
            }
            if (isHighPriority(stack, player)) {
                return slot;
            }
            if (stack.getItem() instanceof ItemFood && regularFoodSlot < 0) {
                regularFoodSlot = slot;
            }
        }
        return regularFoodSlot >= 0 && player.getFoodStats()
            .needFood() ? regularFoodSlot : -1;
    }

    private boolean isUsefulFood(ItemStack stack, EntityPlayer player) {
        if (stack == null || stack.stackSize <= 0) {
            return false;
        }
        if (stack.getItem() == net.minecraft.init.Items.milk_bucket) {
            return hasHarmfulEffect(player);
        }
        if (stack.getItem() == net.minecraft.init.Items.golden_apple) {
            return player.getHealth() * 2.0F < player.getMaxHealth();
        }
        if (!(stack.getItem() instanceof ItemFood)) {
            return false;
        }
        return stack.getItem() != net.minecraft.init.Items.rotten_flesh
            && stack.getItem() != net.minecraft.init.Items.poisonous_potato
            && stack.getItem() != net.minecraft.init.Items.spider_eye;
    }

    private boolean isHighPriority(ItemStack stack, EntityPlayer player) {
        if (stack.getItem() == net.minecraft.init.Items.milk_bucket) {
            return hasHarmfulEffect(player);
        }
        if (stack.getItem() == net.minecraft.init.Items.golden_apple) {
            return player.getHealth() * 2.0F < player.getMaxHealth();
        }
        return false;
    }

    private boolean hasHarmfulEffect(EntityPlayer player) {
        for (Object effectObject : player.getActivePotionEffects()) {
            PotionEffect effect = (PotionEffect) effectObject;
            Potion potion = Potion.potionTypes[effect.getPotionID()];
            if (potion != null && potion.isBadEffect()) {
                return true;
            }
        }
        return false;
    }
}
