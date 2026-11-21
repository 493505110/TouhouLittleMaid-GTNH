package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream MaidExtinguishingTask — vanilla navigation and a server particle burst.
public class EntityAIMaidExtinguish extends EntityAIBase {

    private static final double REACH_SQ = 4.0D;

    private final EntityMaid maid;
    private EntityLivingBase target;
    private int scanCooldown;
    private int pathCooldown;

    public EntityAIMaidExtinguish(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--scanCooldown > 0 || !hasTool()) {
            return false;
        }
        scanCooldown = 12;
        if (maid.isBurning()) {
            target = maid;
            return true;
        }
        EntityLivingBase owner = maid.getOwner();
        if (needsHelp(owner) && maid.getDistanceSqToEntity(owner) <= 144.0D) {
            target = owner;
            return true;
        }
        for (Object candidate : maid.worldObj
            .getEntitiesWithinAABB(EntityTameable.class, maid.boundingBox.expand(2.0D, 1.0D, 2.0D))) {
            EntityTameable pet = (EntityTameable) candidate;
            if (pet.isTamed() && needsHelp(pet)) {
                target = pet;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean continueExecuting() {
        return hasTool() && needsHelp(target) && maid.getDistanceSqToEntity(target) <= 144.0D;
    }

    private boolean hasTool() {
        return findToolHand() >= 0;
    }

    private int findToolHand() {
        return maid.getMaidInventory()
            .findHand(stack -> stack.getItem() == ModItems.EXTINGUISHER);
    }

    private boolean needsHelp(EntityLivingBase entity) {
        return entity != null && entity.isEntityAlive()
            && entity.isBurning()
            && maid.isWithinHomeDistance(
                MathHelper.floor_double(entity.posX),
                MathHelper.floor_double(entity.posY),
                MathHelper.floor_double(entity.posZ));
    }

    @Override
    public void updateTask() {
        if (!continueExecuting()) {
            return;
        }
        if (maid.getDistanceSqToEntity(target) > REACH_SQ) {
            if (--pathCooldown <= 0) {
                pathCooldown = 10;
                maid.getNavigator()
                    .tryMoveToEntityLiving(target, EntityMaid.FOLLOW_SPEED);
            }
            maid.getLookHelper()
                .setLookPositionWithEntity(target, 30.0F, maid.getVerticalFaceSpeed());
            return;
        }
        WorldServer world = (WorldServer) maid.worldObj;
        int x = MathHelper.floor_double(target.posX);
        int y = MathHelper.floor_double(target.posY);
        int z = MathHelper.floor_double(target.posZ);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (world.blockExists(x + dx, y + dy, z + dz)
                        && world.getBlock(x + dx, y + dy, z + dz) == Blocks.fire) {
                        world.setBlockToAir(x + dx, y + dy, z + dz);
                    }
                }
            }
        }
        for (Object entry : world
            .getEntitiesWithinAABB(EntityLivingBase.class, target.boundingBox.expand(2D, 1D, 2D))) {
            EntityLivingBase entity = (EntityLivingBase) entry;
            entity.extinguish();
            if (entity instanceof IMob && entity.isImmuneToFire()) {
                entity.attackEntityFrom(DamageSource.magic, 2.0F);
            }
        }
        target.extinguish();
        world.func_147487_a("cloud", target.posX, target.posY + 0.5D, target.posZ, 24, 0.8D, 0.35D, 0.8D, 0.03D);
        world.playSoundAtEntity(target, "random.fizz", 0.7F, 0.8F);
        int hand = findToolHand();
        ItemStack tool = maid.getItemInHand(hand);
        tool.damageItem(1, maid);
        if (tool.stackSize <= 0) {
            maid.getMaidInventory()
                .setInventorySlotContents(hand, null);
        }
        maid.swingHand(hand);
        target = null;
    }

    @Override
    public void resetTask() {
        target = null;
        maid.getNavigator()
            .clearPathEntity();
        pathCooldown = 0;
    }
}
