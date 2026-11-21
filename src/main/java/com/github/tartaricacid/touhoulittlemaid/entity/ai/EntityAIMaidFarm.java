package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code MaidFarmMoveTask} plus {@code MaidFarmPlantTask}.
 *
 * <p>
 * Scans a box around the maid for the nearest harvestable crop or empty plant
 * spot reported by the active {@link IFarmTask}, walks there and acts once
 * inside {@code getCloseEnoughDist()}. 1.7.10 has no {@code BlockState} or
 * {@code BlockPos}, so the task works on raw coordinates.
 * </p>
 */
public class EntityAIMaidFarm extends EntityAIBase {

    private static final int RADIUS = 8;
    private static final int VERTICAL_RADIUS = 2;
    private static final int MAX_TARGET_TICKS = 300;
    private static final int NO_SLOT = -1;

    private final EntityMaid maid;
    private final IFarmTask task;
    private int scanCooldown;
    private boolean hasTarget;
    private boolean harvesting;
    private int targetX;
    private int targetY;
    private int targetZ;
    private int targetTicks;
    private int seedSlot = NO_SLOT;

    public EntityAIMaidFarm(EntityMaid maid, IFarmTask task) {
        this.maid = maid;
        this.task = task;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 10;
        return findTarget();
    }

    @Override
    public boolean continueExecuting() {
        if (!this.hasTarget || !this.maid.isWithinHomeDistance(this.targetX, this.targetY, this.targetZ)) {
            return false;
        }
        if (++this.targetTicks > MAX_TARGET_TICKS) {
            return false;
        }
        if (this.maid.getDistanceSq(this.targetX + 0.5D, this.targetY + 0.5D, this.targetZ + 0.5D) > 24.0D * 24.0D) {
            return false;
        }
        return this.harvesting ? this.task.canHarvest(this.maid, this.targetX, this.targetY, this.targetZ)
            : this.task.canPlant(this.maid, this.targetX, this.targetY, this.targetZ, findSeed());
    }

    @Override
    public void updateTask() {
        double targetCenterX = this.targetX + 0.5D;
        // PORT: the target now denotes the crop block itself (upstream passes
        // cropPos), so the reach test uses the block centre instead of the
        // soil block plus one used by the old normal-farm-only AI.
        double targetCenterY = this.targetY + 0.5D;
        double targetCenterZ = this.targetZ + 0.5D;
        double reach = this.task.getCloseEnoughDist();
        if (this.maid.getDistanceSq(targetCenterX, targetCenterY, targetCenterZ) > reach * reach) {
            // PORT: 1.7.10 PathNavigate does not recalculate a lost path.
            if (this.maid.getNavigator()
                .noPath()) {
                // Walking to the block centre fails for solid crops such as
                // melons/pumpkins (the centre is inside a collision box), so
                // approach a point just short of the crop instead.
                double dx = targetCenterX - this.maid.posX;
                double dz = targetCenterZ - this.maid.posZ;
                double length = Math.sqrt(dx * dx + dz * dz);
                if (length < 1.0E-4D) {
                    dx = 1.0D;
                    dz = 0.0D;
                    length = 1.0D;
                }
                double approachX = targetCenterX - dx / length * 1.2D;
                double approachZ = targetCenterZ - dz / length * 1.2D;
                this.maid.getNavigator()
                    .tryMoveToXYZ(approachX, this.targetY, approachZ, EntityMaid.FOLLOW_SPEED);
            }
            return;
        }
        if (this.harvesting) {
            this.task.harvest(this.maid, this.targetX, this.targetY, this.targetZ);
        } else {
            plant();
        }
        this.hasTarget = false;
        this.scanCooldown = 10;
    }

    @Override
    public void resetTask() {
        this.hasTarget = false;
        this.targetTicks = 0;
        this.seedSlot = NO_SLOT;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private boolean findTarget() {
        World world = this.maid.worldObj;
        int centerX = MathHelper.floor_double(this.maid.posX);
        int centerY = MathHelper.floor_double(this.maid.posY);
        int centerZ = MathHelper.floor_double(this.maid.posZ);
        ItemStack seed = findSeed();

        boolean harvestFound = false;
        boolean plantFound = false;
        double bestHarvestSq = Double.MAX_VALUE;
        double bestPlantSq = Double.MAX_VALUE;
        int harvestX = 0;
        int harvestY = 0;
        int harvestZ = 0;
        int plantX = 0;
        int plantY = 0;
        int plantZ = 0;

        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                for (int dy = -VERTICAL_RADIUS; dy <= VERTICAL_RADIUS; dy++) {
                    int x = centerX + dx;
                    int y = centerY + dy;
                    int z = centerZ + dz;
                    if (!world.blockExists(x, y, z) || !this.maid.isWithinHomeDistance(x, y, z)) {
                        continue;
                    }
                    double distanceSq = dx * dx + dy * dy + dz * dz;
                    if (distanceSq > RADIUS * RADIUS) {
                        continue;
                    }
                    if (distanceSq < bestHarvestSq && this.task.canHarvest(this.maid, x, y, z)) {
                        bestHarvestSq = distanceSq;
                        harvestX = x;
                        harvestY = y;
                        harvestZ = z;
                        harvestFound = true;
                    }
                    if (seed != null && distanceSq < bestPlantSq && this.task.canPlant(this.maid, x, y, z, seed)) {
                        bestPlantSq = distanceSq;
                        plantX = x;
                        plantY = y;
                        plantZ = z;
                        plantFound = true;
                    }
                }
            }
        }

        this.targetTicks = 0;
        if (harvestFound) {
            this.harvesting = true;
            this.hasTarget = true;
            this.targetX = harvestX;
            this.targetY = harvestY;
            this.targetZ = harvestZ;
            return true;
        }
        if (plantFound) {
            this.harvesting = false;
            this.hasTarget = true;
            this.targetX = plantX;
            this.targetY = plantY;
            this.targetZ = plantZ;
            return true;
        }
        this.hasTarget = false;
        return false;
    }

    private void plant() {
        ItemStack seed = findSeed();
        if (seed == null || this.seedSlot == NO_SLOT) {
            return;
        }
        this.task.plant(this.maid, this.targetX, this.targetY, this.targetZ, seed);
        this.maid.getMaidInventory()
            .decrStackSize(this.seedSlot, 1);
    }

    private ItemStack findSeed() {
        this.seedSlot = NO_SLOT;
        ItemStack main = this.maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        if (this.task.isSeed(this.maid, main)) {
            this.seedSlot = MaidInventory.MAIN_HAND;
            return main;
        }
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (this.task.isSeed(this.maid, stack)) {
                this.seedSlot = slot;
                return stack;
            }
        }
        return null;
    }

    /**
     * PORT: {@code EntityMaid#destroyBlock}. Collects the vanilla drops, plays
     * the destroy particle and stores everything in the maid backpack; any
     * overflow is spawned as an item entity because the maid has no place for
     * it.
     */
    public static void breakBlockIntoInventory(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        List<ItemStack> drops = block.getDrops(world, x, y, z, meta, 0);
        world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) | (meta << 12));
        world.setBlockToAir(x, y, z);
        storeDrops(maid, x, y, z, drops);
    }

    /** Moves drops into the maid backpack, spawning the overflow at the block. */
    public static void storeDrops(EntityMaid maid, int x, int y, int z, List<ItemStack> drops) {
        World world = maid.worldObj;
        for (ItemStack drop : drops) {
            if (drop == null || drop.stackSize <= 0) {
                continue;
            }
            ItemStack remaining = maid.getMaidInventory()
                .addItemStackToInventory(drop);
            if (remaining != null) {
                world.spawnEntityInWorld(new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, remaining));
            }
        }
    }
}
