package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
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
 * 1.7.10 merges short grass and dead bushes into {@code Blocks.tallgrass}
 * (metadata 0 is the dead bush), and both grass kinds live in
 * {@code Blocks.double_plant} where the upper half carries metadata bit 8.
 * Only the lower half is harvested; both halves are removed.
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
        int meta = world.getBlockMetadata(x, y, z);
        if (block == Blocks.tallgrass) {
            // Metadata 0 is the dead bush, which upstream does not harvest.
            return meta != 0;
        }
        if (block == Blocks.double_plant) {
            return (meta & 8) == 0;
        }
        return block instanceof BlockFlower;
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (block == Blocks.double_plant && (meta & 8) == 0) {
            List<ItemStack> drops = new ArrayList<>(block.getDrops(world, x, y, z, meta, 0));
            world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) | (meta << 12));
            world.setBlockToAir(x, y, z);
            world.setBlockToAir(x, y + 1, z);
            EntityAIMaidFarm.storeDrops(maid, x, y, z, drops);
            return;
        }
        EntityAIMaidFarm.breakBlockIntoInventory(maid, x, y, z);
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
