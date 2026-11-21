package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskNormalFarm} (uid {@code farm}).
 *
 * <p>
 * 1.7.10 has no {@code BlockState} or {@code CropBlock#isMaxAge}, so maturity
 * is {@code BlockCrops} metadata 7 and the plant block comes from the seed
 * item's {@link IPlantable} contract. Harvesting mirrors upstream's non-destroy
 * mode: drops go straight into the maid backpack and the crop is reset to age
 * 0 so it regrows. With a hoe in the main hand the maid destroys the crop
 * instead. {@code ISpecialCropHandler} is not ported.
 * </p>
 */
public class TaskNormalFarm implements IFarmTask {

    public static final String ID = "touhou_little_maid:farm";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.iron_hoe);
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
        return stack != null && stack.stackSize > 0 && getPlant(maid, stack, 0, 0, 0) instanceof BlockCrops;
    }

    @Override
    public boolean canHarvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        // 1.7.10 crops: wheat/carrots/potatoes all extend BlockCrops and use
        // metadata 0..7, where 7 is fully grown.
        return block instanceof BlockCrops && world.getBlockMetadata(x, y, z) >= 7;
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        List<ItemStack> drops = new ArrayList<>(block.getDrops(world, x, y, z, meta, 0));
        // PORT: on 1.7.10 BlockCrops#getDrops only returns seeds; the crop
        // item itself is spawned by BlockCrops#harvestBlock. Add it manually
        // so harvesting through the maid matches a player harvest.
        ItemStack produce = getCropProduce(block);
        if (produce != null) {
            drops.add(produce);
        }
        world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) | (meta << 12));
        if (isDestroyMode(maid)) {
            world.setBlockToAir(x, y, z);
        } else {
            // Reset to age 0 instead of removing the block so the crop regrows.
            world.setBlockMetadataWithNotify(x, y, z, 0, 3);
        }
        EntityAIMaidFarm.storeDrops(maid, x, y, z, drops);
    }

    @Override
    public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        World world = maid.worldObj;
        if (!world.isAirBlock(x, y, z)) {
            return false;
        }
        Block plant = getPlant(maid, seed, x, y, z);
        if (!(plant instanceof BlockCrops)) {
            return false;
        }
        Block soil = world.getBlock(x, y - 1, z);
        return soil.canSustainPlant(world, x, y - 1, z, ForgeDirection.UP, (IPlantable) seed.getItem());
    }

    @Override
    public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        Block plant = getPlant(maid, seed, x, y, z);
        if (plant instanceof BlockCrops) {
            maid.worldObj.setBlock(x, y, z, plant, 0, 3);
        }
    }

    @Override
    public double getCloseEnoughDist() {
        return 2.5D;
    }

    private static boolean isDestroyMode(EntityMaid maid) {
        ItemStack held = maid.getHeldItem();
        return held != null && held.getItem() instanceof ItemHoe;
    }

    /**
     * PORT: 1.7.10 has no loot table for crops. The three vanilla
     * {@code BlockCrops} return their crop item only from
     * {@code harvestBlock}, so map them explicitly.
     */
    private static ItemStack getCropProduce(Block block) {
        if (block == Blocks.wheat) {
            return new ItemStack(Items.wheat);
        }
        if (block == Blocks.carrots) {
            return new ItemStack(Items.carrot);
        }
        if (block == Blocks.potatoes) {
            return new ItemStack(Items.potato);
        }
        return null;
    }

    private static Block getPlant(EntityMaid maid, ItemStack seed, int x, int y, int z) {
        if (seed == null || !(seed.getItem() instanceof IPlantable)) {
            return null;
        }
        return ((IPlantable) seed.getItem()).getPlant(maid.worldObj, x, y, z);
    }
}
