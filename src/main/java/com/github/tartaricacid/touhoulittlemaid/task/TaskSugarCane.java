package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Direction;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.compat.etfuturum.EtFuturumBlockCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskSugarCane}.
 *
 * <p>
 * Upstream checks {@code BlockTags.DIRT}/{@code BlockTags.SAND} for the base
 * and a neighbouring water fluid when planting. 1.7.10 has no tags and the
 * {@code EnumPlantType.Beach} branch of {@code Block#canSustainPlant} also
 * accepts a sugar cane block below (stacking), so the soil and water checks
 * are done explicitly here to match upstream.
 * </p>
 */
public class TaskSugarCane implements IFarmTask {

    public static final String ID = "touhou_little_maid:sugar_cane";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.reeds);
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
        return stack != null && stack.stackSize > 0 && stack.getItem() == Items.reeds;
    }

    @Override
    public boolean canHarvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        // PORT: upstream requires two sugar cane blocks above a dirt/sand base.
        if (world.getBlock(x, y, z) != Blocks.reeds || world.getBlock(x, y - 1, z) != Blocks.reeds) {
            return false;
        }
        return isSoil(world.getBlock(x, y - 2, z));
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z) {
        EntityAIMaidFarm.breakBlockIntoInventory(maid, x, y, z);
    }

    @Override
    public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        World world = maid.worldObj;
        if (!isSeed(maid, seed) || !EntityAIMaidFarm.canReplaceForPlanting(world, x, y, z)
            || !isSoil(world.getBlock(x, y - 1, z))) {
            return false;
        }
        for (int direction = 0; direction < 4; direction++) {
            int waterX = x + Direction.offsetX[direction];
            int waterZ = z + Direction.offsetZ[direction];
            Block waterSource = world.getBlock(waterX, y - 1, waterZ);
            if (waterSource.getMaterial() == Material.water || EtFuturumBlockCompat.isFrostedIce(waterSource)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        plantAtWorkSite(maid, x, y, z, seed);
    }

    @Override
    public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        return canPlant(maid, x, y, z, seed) ? EntityAIMaidFarm.placeCrop(maid.worldObj, x, y, z, Blocks.reeds, 0) : 0;
    }

    @Override
    public double getCloseEnoughDist() {
        return 2.0D;
    }

    private static boolean isSoil(Block block) {
        return block == Blocks.grass || block == Blocks.dirt || block == Blocks.mycelium || block == Blocks.sand;
    }
}
