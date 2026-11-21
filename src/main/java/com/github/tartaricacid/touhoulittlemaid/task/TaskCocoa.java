package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Direction;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskCocoa}.
 *
 * <p>
 * 1.7.10 cocoa stores {@code age << 2 | facing} in its metadata, so age 2
 * (fully grown) is {@code (meta & 12) >> 2 >= 2}. The facing points at the
 * jungle log it hangs on; 1.7.10 has no {@code BlockTags.JUNGLE_LOGS}, so the
 * check is {@code Blocks.log} with variant 3.
 * </p>
 */
public class TaskCocoa implements IFarmTask {

    public static final String ID = "touhou_little_maid:cocoa";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.dye, 1, 3);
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
        return stack != null && stack.stackSize > 0 && stack.getItem() == Items.dye && stack.getItemDamage() == 3;
    }

    @Override
    public boolean canHarvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        return world.getBlock(x, y, z) == Blocks.cocoa && ((world.getBlockMetadata(x, y, z) & 12) >> 2) >= 2;
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z) {
        EntityAIMaidFarm.breakBlockIntoInventory(maid, x, y, z);
    }

    @Override
    public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        World world = maid.worldObj;
        if (!isSeed(maid, seed) || !world.isAirBlock(x, y, z)) {
            return false;
        }
        return findLogDirection(world, x, y, z) >= 0;
    }

    @Override
    public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        int direction = findLogDirection(maid.worldObj, x, y, z);
        if (direction >= 0) {
            maid.worldObj.setBlock(x, y, z, Blocks.cocoa, direction, 3);
        }
    }

    @Override
    public double getCloseEnoughDist() {
        return 2.5D;
    }

    /**
     * Returns the cocoa facing value that points from the empty spot at
     * {@code (x, y, z)} at the adjacent jungle log, or -1 when there is none.
     */
    private static int findLogDirection(World world, int x, int y, int z) {
        for (int direction = 0; direction < 4; direction++) {
            int logX = x + Direction.offsetX[direction];
            int logZ = z + Direction.offsetZ[direction];
            if (world.getBlock(logX, y, logZ) == Blocks.log && (world.getBlockMetadata(logX, y, logZ) & 3) == 3) {
                return direction;
            }
        }
        return -1;
    }
}
