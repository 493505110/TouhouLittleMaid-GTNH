package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;
import java.util.Random;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.IShearable;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// PORT: upstream MaidShearTask; 1.7.10 uses IShearable and the Brain-visible entity snapshot.
public class EntityAIMaidShears extends EntityAIBase {

    private static final double REACH_SQ = 4.0D;
    private static final int MAX_TARGET_DISTANCE = 24;

    private final EntityMaid maid;
    private EntityLivingBase target;
    private PathEntity initialPath;
    private int scanCooldown;
    private int targetTicks;

    public EntityAIMaidShears(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    private int shearsHand() {
        for (int hand = MaidInventory.MAIN_HAND; hand <= MaidInventory.OFF_HAND; hand++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(hand);
            if (stack != null && stack.getItem() instanceof ItemShears) {
                return hand;
            }
        }
        return -1;
    }

    @Override
    public boolean shouldExecute() {
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 12 + this.maid.getRNG()
            .nextInt(12);
        int hand = shearsHand();
        if (hand < 0) {
            return false;
        }
        ItemStack shears = this.maid.getMaidInventory()
            .getStackInSlot(hand);
        this.target = null;
        this.initialPath = null;
        double nearestDistanceSq = Double.MAX_VALUE;
        for (EntityLivingBase candidate : this.maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(List.of())) {
            if (!(candidate instanceof IShearable shearable) || !candidate.isEntityAlive()
                || !this.maid.isWithinHome(candidate)
                || !this.maid.getEntitySenses()
                    .canSee(candidate)) {
                continue;
            }
            int x = MathHelper.floor_double(candidate.posX);
            int y = MathHelper.floor_double(candidate.posY);
            int z = MathHelper.floor_double(candidate.posZ);
            if (!shearable.isShearable(shears, this.maid.worldObj, x, y, z)) {
                continue;
            }
            double distanceSq = this.maid.getDistanceSqToEntity(candidate);
            if (distanceSq >= nearestDistanceSq) {
                continue;
            }
            PathEntity path = distanceSq < REACH_SQ ? null
                : this.maid.getNavigator()
                    .getPathToEntityLiving(candidate);
            if (distanceSq >= REACH_SQ && !pathEndsWithinReach(path, candidate)) {
                continue;
            }
            this.target = candidate;
            this.initialPath = path;
            nearestDistanceSq = distanceSq;
        }
        this.targetTicks = 0;
        return this.target != null;
    }

    private boolean pathEndsWithinReach(PathEntity path, EntityLivingBase candidate) {
        if (path == null || path.getCurrentPathLength() == 0 || path.getFinalPathPoint() == null) {
            return false;
        }
        PathPoint endpoint = path.getFinalPathPoint();
        double dx = candidate.posX - (endpoint.xCoord + 0.5D);
        double dy = candidate.boundingBox.minY - endpoint.yCoord;
        double dz = candidate.posZ - (endpoint.zCoord + 0.5D);
        return dx * dx + dy * dy + dz * dz < REACH_SQ;
    }

    @Override
    public void startExecuting() {
        if (this.initialPath != null) {
            this.maid.getNavigator()
                .setPath(this.initialPath, EntityMaid.TASK_SPEED);
        }
    }

    @Override
    public boolean continueExecuting() {
        return isShearableTarget() && ++this.targetTicks < 300
            && this.maid.getDistanceSqToEntity(this.target) < (double) MAX_TARGET_DISTANCE * MAX_TARGET_DISTANCE;
    }

    @Override
    public void updateTask() {
        if (this.target == null) {
            return;
        }
        int hand = shearsHand();
        if (hand < 0) {
            return;
        }
        if (this.maid.getDistanceSqToEntity(this.target) >= REACH_SQ) {
            this.maid.getNavigator()
                .tryMoveToEntityLiving(this.target, EntityMaid.TASK_SPEED);
            return;
        }
        this.maid.getNavigator()
            .clearPathEntity();
        if (!this.maid.getEntitySenses()
            .canSee(this.target)) {
            return;
        }
        ItemStack shears = this.maid.getMaidInventory()
            .getStackInSlot(hand);
        IShearable shearable = (IShearable) this.target;
        int x = MathHelper.floor_double(this.target.posX);
        int y = MathHelper.floor_double(this.target.posY);
        int z = MathHelper.floor_double(this.target.posZ);
        if (!shearable.isShearable(shears, this.maid.worldObj, x, y, z)) {
            this.target = null;
            return;
        }
        List<ItemStack> drops = shearable.onSheared(
            shears,
            this.maid.worldObj,
            x,
            y,
            z,
            EnchantmentHelper.getEnchantmentLevel(Enchantment.fortune.effectId, shears));
        Random random = this.maid.getRNG();
        if (drops != null) {
            for (ItemStack drop : drops) {
                EntityItem item = this.target.entityDropItem(drop, 1.0F);
                if (item != null) {
                    item.motionY += random.nextFloat() * 0.05F;
                    item.motionX += (random.nextFloat() - random.nextFloat()) * 0.1F;
                    item.motionZ += (random.nextFloat() - random.nextFloat()) * 0.1F;
                }
            }
        }
        shears.damageItem(1, this.maid);
        if (shears.stackSize <= 0) {
            this.maid.getMaidInventory()
                .setInventorySlotContents(hand, null);
        }
        this.maid.swingHand(hand);
        this.target = null;
    }

    private boolean isShearableTarget() {
        if (!(this.target instanceof IShearable shearable) || !this.target.isEntityAlive()
            || !this.maid.isWithinHome(this.target)) {
            return false;
        }
        int hand = shearsHand();
        if (hand < 0) {
            return false;
        }
        int x = MathHelper.floor_double(this.target.posX);
        int y = MathHelper.floor_double(this.target.posY);
        int z = MathHelper.floor_double(this.target.posZ);
        return shearable.isShearable(
            this.maid.getMaidInventory()
                .getStackInSlot(hand),
            this.maid.worldObj,
            x,
            y,
            z);
    }

    @Override
    public void resetTask() {
        this.target = null;
        this.initialPath = null;
        this.targetTicks = 0;
        this.maid.getNavigator()
            .clearPathEntity();
    }
}
