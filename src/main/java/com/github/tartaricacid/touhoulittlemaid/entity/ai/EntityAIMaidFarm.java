package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code TaskNormalFarm} plus {@code MaidFarmMoveTask} /
 * {@code MaidFarmPlantTask}. 1.7.10 has no {@code BlockState} or
 * {@code CropBlock#isMaxAge}, so maturity is {@code BlockCrops} metadata 7;
 * the plant block comes from the seed item's {@link IPlantable} contract
 * instead of {@code ItemNameBlockItem#getBlock}.
 *
 * <p>
 * Harvesting mirrors upstream's non-destroy mode: drops go straight into the
 * maid backpack and the crop is reset to age 0 so it regrows. Destroy mode
 * (hoe in the main hand) is not ported yet — record it in PORTING_TODO.
 * </p>
 */
public class EntityAIMaidFarm extends EntityAIBase {

    private static final int RADIUS = 8;
    private static final int VERTICAL_RADIUS = 2;
    private static final double REACH_SQ = 6.25D;
    private static final int MAX_TARGET_TICKS = 300;
    private static final int NO_SLOT = -1;

    private final EntityMaid maid;
    private int scanCooldown;
    private boolean hasTarget;
    private boolean harvesting;
    private int targetX;
    private int targetY;
    private int targetZ;
    private int targetTicks;
    private int seedSlot = NO_SLOT;

    public EntityAIMaidFarm(EntityMaid maid) {
        this.maid = maid;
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
        if (!this.hasTarget) {
            return false;
        }
        if (++this.targetTicks > MAX_TARGET_TICKS) {
            return false;
        }
        if (this.maid.getDistanceSq(this.targetX + 0.5D, this.targetY + 0.5D, this.targetZ + 0.5D) > 24.0D * 24.0D) {
            return false;
        }
        return this.harvesting ? isHarvestable(this.targetX, this.targetY, this.targetZ)
            : isPlantable(this.targetX, this.targetY, this.targetZ, findSeed());
    }

    @Override
    public void updateTask() {
        double targetCenterX = this.targetX + 0.5D;
        double targetCenterY = this.targetY + 1.0D;
        double targetCenterZ = this.targetZ + 0.5D;
        if (this.maid.getDistanceSq(targetCenterX, targetCenterY, targetCenterZ) > REACH_SQ) {
            // PORT: 1.7.10 PathNavigate does not recalculate a lost path.
            if (this.maid.getNavigator()
                .noPath()) {
                this.maid.getNavigator()
                    .tryMoveToXYZ(targetCenterX, targetCenterY, targetCenterZ, EntityMaid.FOLLOW_SPEED);
            }
            return;
        }
        if (this.harvesting) {
            harvest();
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
                    if (!world.blockExists(x, y, z)) {
                        continue;
                    }
                    double distanceSq = dx * dx + dy * dy + dz * dz;
                    if (distanceSq > RADIUS * RADIUS) {
                        continue;
                    }
                    if (distanceSq < bestHarvestSq && isHarvestable(x, y, z)) {
                        bestHarvestSq = distanceSq;
                        harvestX = x;
                        harvestY = y;
                        harvestZ = z;
                        harvestFound = true;
                    }
                    if (seed != null && distanceSq < bestPlantSq && isPlantable(x, y, z, seed)) {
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

    private boolean isHarvestable(int x, int y, int z) {
        World world = this.maid.worldObj;
        Block block = world.getBlock(x, y, z);
        // 1.7.10 crops: wheat/carrots/potatoes all extend BlockCrops and use
        // metadata 0..7, where 7 is fully grown.
        return block instanceof BlockCrops && world.getBlockMetadata(x, y, z) >= 7;
    }

    private boolean isPlantable(int x, int y, int z, ItemStack seed) {
        if (seed == null) {
            return false;
        }
        World world = this.maid.worldObj;
        if (!world.isAirBlock(x, y + 1, z)) {
            return false;
        }
        Block plant = getPlant(seed, x, y + 1, z);
        if (!(plant instanceof BlockCrops)) {
            return false;
        }
        Block soil = world.getBlock(x, y, z);
        return soil.canSustainPlant(world, x, y, z, ForgeDirection.UP, (IPlantable) seed.getItem());
    }

    private void harvest() {
        World world = this.maid.worldObj;
        Block block = world.getBlock(this.targetX, this.targetY, this.targetZ);
        if (!(block instanceof BlockCrops)) {
            return;
        }
        int meta = world.getBlockMetadata(this.targetX, this.targetY, this.targetZ);
        if (meta < 7) {
            return;
        }
        List<ItemStack> drops = block.getDrops(world, this.targetX, this.targetY, this.targetZ, meta, 0);
        // PORT: on 1.7.10 BlockCrops#getDrops only returns seeds; the crop
        // item itself is spawned by BlockCrops#harvestBlock. Add it manually
        // so harvesting through the maid matches a player harvest.
        ItemStack produce = getCropProduce(block);
        if (produce != null) {
            drops.add(produce);
        }
        world.playAuxSFX(2001, this.targetX, this.targetY, this.targetZ, Block.getIdFromBlock(block) | (meta << 12));
        // Reset to age 0 instead of removing the block so the crop regrows.
        world.setBlockMetadataWithNotify(this.targetX, this.targetY, this.targetZ, 0, 3);
        for (ItemStack drop : drops) {
            ItemStack remaining = this.maid.getMaidInventory()
                .addItemStackToInventory(drop);
            if (remaining != null) {
                // Block#dropBlockAsItem(World,int,int,int,ItemStack) is
                // protected on 1.7.10, so spawn the leftover manually.
                world.spawnEntityInWorld(
                    new EntityItem(world, this.targetX + 0.5D, this.targetY + 0.5D, this.targetZ + 0.5D, remaining));
            }
        }
    }

    private void plant() {
        ItemStack seed = findSeed();
        if (seed == null || this.seedSlot == NO_SLOT) {
            return;
        }
        Block plant = getPlant(seed, this.targetX, this.targetY + 1, this.targetZ);
        if (!(plant instanceof BlockCrops)) {
            return;
        }
        this.maid.worldObj.setBlock(this.targetX, this.targetY + 1, this.targetZ, plant, 0, 3);
        this.maid.getMaidInventory()
            .decrStackSize(this.seedSlot, 1);
    }

    /**
     * PORT: 1.7.10 has no loot table for crops. The three vanilla
     * {@code BlockCrops} return their crop item only from
     * {@code harvestBlock}, so map them explicitly.
     */
    private ItemStack getCropProduce(Block block) {
        if (block == net.minecraft.init.Blocks.wheat) {
            return new ItemStack(net.minecraft.init.Items.wheat);
        }
        if (block == net.minecraft.init.Blocks.carrots) {
            return new ItemStack(net.minecraft.init.Items.carrot);
        }
        if (block == net.minecraft.init.Blocks.potatoes) {
            return new ItemStack(net.minecraft.init.Items.potato);
        }
        return null;
    }

    private ItemStack findSeed() {
        this.seedSlot = NO_SLOT;
        ItemStack main = this.maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        if (isSeed(main)) {
            this.seedSlot = MaidInventory.MAIN_HAND;
            return main;
        }
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (isSeed(stack)) {
                this.seedSlot = slot;
                return stack;
            }
        }
        return null;
    }

    private boolean isSeed(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && getPlant(stack, 0, 0, 0) instanceof BlockCrops;
    }

    private Block getPlant(ItemStack seed, int x, int y, int z) {
        if (!(seed.getItem() instanceof IPlantable)) {
            return null;
        }
        return ((IPlantable) seed.getItem()).getPlant(this.maid.worldObj, x, y, z);
    }
}
