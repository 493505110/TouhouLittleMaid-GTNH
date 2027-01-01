package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayDeque;
import java.util.Deque;

import net.minecraft.block.material.Material;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidSwimPathFinder;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidFoodEffects;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream MaidBreathAirTask / MaidBreathAirStopTask. 1.7.10 has no aquatic node evaluator.
public final class EntityAIMaidBreath extends EntityAIBase {

    private static final int LOW_AIR = 100;
    private static final int RECOVERED_AIR = 290;
    private static final int REPATH_TICKS = 16;
    private static final double SWIM_SPEED = 0.20D;

    private final EntityMaid maid;
    private final MaidItemUse itemUse;
    private int potionSlot;
    private int recheckTicks;
    private boolean routeStopped;
    private Deque<Vec3> route = new ArrayDeque<>();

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
            .findItemOrRequest(EntityAIMaidBreath::isBreathingItem);
        return potionSlot >= 0 || canSurface();
    }

    @Override
    public void startExecuting() {
        maid.getBrain()
            .eraseMemory(MaidBrain.GOING_TO_BREATH);
        maid.getNavigator()
            .clearPathEntity();
        recheckTicks = 0;
        routeStopped = false;
        if (potionSlot >= 0) {
            itemUse.start(potionSlot, maid::startBreathingItem);
        }
    }

    @Override
    public boolean continueExecuting() {
        return itemUse.isActive() ? maid.isEntityAlive() && !maid.isSleeping()
            : maid.getAir() < (routeStopped ? LOW_AIR : RECOVERED_AIR) && isAtRisk() && canSurface();
    }

    @Override
    public void updateTask() {
        // PORT: MaidBreathAirStopTask clears the route independently of consuming a breath item.
        int air = maid.getAir();
        boolean atRisk = isAtRisk();
        if (air >= RECOVERED_AIR || !atRisk) {
            routeStopped = true;
            route.clear();
            maid.getBrain()
                .eraseMemory(MaidBrain.GOING_TO_BREATH);
        }
        if (routeStopped) {
            if (air >= LOW_AIR || !atRisk) return;
            routeStopped = false;
            recheckTicks = 0;
        }
        // Surface while drinking if possible, in case air runs out first.
        if (!canSurface()) {
            return;
        }
        if (--recheckTicks <= 0) {
            route = new MaidSwimPathFinder(maid).findAir();
            recheckTicks = REPATH_TICKS;
            if (!route.isEmpty() && tryRescueToOwner()) {
                route.clear();
                maid.getBrain()
                    .eraseMemory(MaidBrain.GOING_TO_BREATH);
                return;
            }
            if (route.isEmpty()) {
                maid.getBrain()
                    .eraseMemory(MaidBrain.GOING_TO_BREATH);
            } else {
                maid.getBrain()
                    .setMemory(MaidBrain.GOING_TO_BREATH, Boolean.TRUE);
            }
        }
        while (!route.isEmpty()) {
            Vec3 next = route.getFirst();
            double dx = next.xCoord - maid.posX;
            double dy = next.yCoord - maid.boundingBox.minY;
            double dz = next.zCoord - maid.posZ;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > 0.06D) {
                double scale = Math.min(1.0D, SWIM_SPEED / distance);
                maid.swimTowards(dx * scale, dy * scale, dz * scale);
                return;
            }
            route.removeFirst();
            recheckTicks = REPATH_TICKS;
        }
        maid.motionY = Math.max(0.18D, maid.motionY);
    }

    @Override
    public void resetTask() {
        itemUse.reset();
        route.clear();
        routeStopped = false;
        maid.getBrain()
            .eraseMemory(MaidBrain.GOING_TO_BREATH);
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

    private boolean tryRescueToOwner() {
        var owner = maid.getOwner();
        // PORT: upstream MaidFollowOwnerTask#maidStateConditions also gates emergency teleport.
        return !maid.isHomeMode() && owner != null
            && owner.isEntityAlive()
            && owner.worldObj == maid.worldObj
            && !owner.isInsideOfMaterial(Material.water)
            && maid.teleportToOwner(owner);
    }

    private static boolean isBreathingItem(ItemStack stack) {
        if (stack.getItem() instanceof ItemPotion potion) {
            if (ItemPotion.isSplash(stack.getItemDamage())) {
                return false;
            }
            var effects = potion.getEffects(stack);
            return effects != null && effects.stream()
                .anyMatch(effect -> effect.getPotionID() == Potion.waterBreathing.id);
        }
        return stack.getItem() instanceof ItemFood food && MaidFoodEffects.hasEffect(food, Potion.waterBreathing.id);
    }

}
