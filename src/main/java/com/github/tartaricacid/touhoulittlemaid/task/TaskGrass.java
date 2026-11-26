package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFlower;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskGrass} (clears grass and flowers).
 *
 * <p>
 * 1.7.10 uses {@code Blocks.tallgrass} metadata 1 and 2 for grass and fern.
 * Either half of a double plant can be targeted. The lower half holds the
 * plant type and supplies the drops.
 * </p>
 */
public class TaskGrass implements IFarmTask {

    public static final String ID = "touhou_little_maid:grass";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Blocks.tallgrass, 1, 1);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.environmentSound(maid, "mode.farm", 0.5F);
    }

    @Override
    public boolean isSeed(EntityMaid maid, ItemStack stack) {
        return false;
    }

    @Override
    public boolean canHarvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        if (block == Blocks.tallgrass) {
            return world.getBlockMetadata(x, y, z) != 0;
        }
        if (block == Blocks.double_plant) {
            boolean upper = BlockDoublePlant.func_149887_c(world.getBlockMetadata(x, y, z));
            int otherY = upper ? y - 1 : y + 1;
            return !isDoublePlantHalf(world, x, otherY, z, !upper) || block.canEntityDestroy(world, x, otherY, z, maid);
        }
        return block instanceof BlockFlower;
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        if (!canHarvest(maid, x, y, z) || !block.canEntityDestroy(world, x, y, z, maid)) {
            return;
        }
        if (block != Blocks.double_plant) {
            EntityAIMaidFarm.breakBlockIntoInventory(maid, x, y, z);
            return;
        }
        boolean upper = BlockDoublePlant.func_149887_c(world.getBlockMetadata(x, y, z));
        if (upper && !isDoublePlantHalf(world, x, y - 1, z, false)) {
            EntityAIMaidFarm.removeBlock(maid, x, y, z, false);
            return;
        }
        int lowerY = upper ? y - 1 : y;
        boolean paired = isDoublePlantHalf(world, x, lowerY + 1, z, true);
        // Breaking the lower half normally clears the upper half with a neighbor update.
        if (EntityAIMaidFarm.removeBlock(maid, x, lowerY, z, true) && paired
            && isDoublePlantHalf(world, x, lowerY + 1, z, true)) {
            world.setBlockToAir(x, lowerY + 1, z);
        }
    }

    private static boolean isDoublePlantHalf(World world, int x, int y, int z, boolean upper) {
        return world.getBlock(x, y, z) == Blocks.double_plant
            && BlockDoublePlant.func_149887_c(world.getBlockMetadata(x, y, z)) == upper;
    }

    @Override
    public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        return false;
    }

    @Override
    public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {}

    @Override
    public double getCloseEnoughDist() {
        return 2.5D;
    }
}
