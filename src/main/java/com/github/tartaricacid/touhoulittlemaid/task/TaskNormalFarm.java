package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.EnumPlantType;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.ISpecialCropHandler;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.crop.SpecialCropManager;
import com.github.tartaricacid.touhoulittlemaid.util.MaidBlockPlacement;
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
 * instead. {@code ISpecialCropHandler} handles registered seed and crop
 * overrides before default seed/harvest rules. Crop-type plantables need not extend BlockCrops.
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
        ISpecialCropHandler handler = stack == null ? null : SpecialCropManager.getItemSeedHandler(stack.getItem());
        if (handler != null) {
            return handler.isSeed(maid, stack);
        }
        if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof IPlantable plantable)) {
            return false;
        }
        Block plant = plantable.getPlant(maid.worldObj, 0, 0, 0);
        return plantable.getPlantType(maid.worldObj, 0, 0, 0) == EnumPlantType.Crop && plant != null
            && plant != Blocks.air;
    }

    @Override
    public boolean canHarvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        ISpecialCropHandler handler = SpecialCropManager.getBlockCropHandler(block);
        if (handler != null) {
            return handler.canHarvest(maid, x, y, z, block, world.getBlockMetadata(x, y, z));
        }
        // 1.7.10 crops: wheat/carrots/potatoes all extend BlockCrops and use
        // metadata 0..7, where 7 is fully grown.
        return block instanceof BlockCrops && world.getBlockMetadata(x, y, z) >= 7;
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        ISpecialCropHandler handler = SpecialCropManager.getBlockCropHandler(block);
        if (handler != null) {
            handler.harvest(maid, x, y, z, block, meta, isDestroyMode(maid));
            return;
        }
        // PORT: upstream TaskNormalFarm#harvest supplies the main-hand tool only for regrowth.
        boolean destroyMode = isDestroyMode(maid);
        int fortune = destroyMode ? 0 : EnchantmentHelper.getFortuneModifier(maid);
        List<ItemStack> drops = meta == 7
            && (block == Blocks.wheat || block == Blocks.carrots || block == Blocks.potatoes)
                ? matureDrops(world, block, fortune)
                : block.getDrops(world, x, y, z, meta, fortune);
        world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) | (meta << 12));
        if (destroyMode) {
            world.setBlockToAir(x, y, z);
        } else {
            // Reset to age 0 instead of removing the block so the crop regrows.
            world.setBlockMetadataWithNotify(x, y, z, 0, 3);
        }
        EntityAIMaidFarm.storeDrops(maid, x, y, z, drops);
    }

    // PORT: 1.20.1 wheat, carrots and potatoes loot tables use binomial_with_bonus_count.
    private static List<ItemStack> matureDrops(World world, Block crop, int fortune) {
        List<ItemStack> drops = new ArrayList<>(2);
        int count = 1;
        for (int i = 0; i < 3 + fortune; i++) {
            if (world.rand.nextFloat() < 0.5714286F) count++;
        }
        if (crop == Blocks.wheat) {
            drops.add(new ItemStack(Items.wheat));
            drops.add(new ItemStack(Items.wheat_seeds, count));
        } else {
            drops.add(new ItemStack(crop == Blocks.carrots ? Items.carrot : Items.potato, count + 1));
            if (crop == Blocks.potatoes && world.rand.nextFloat() < 0.02F) {
                drops.add(new ItemStack(Items.poisonous_potato));
            }
        }
        return drops;
    }

    @Override
    public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        // PORT: upstream TaskNormalFarm#canPlant resolves the support block before the seed.
        // Existing 1.7.10 callbacks retain crop-height coordinates.
        World world = maid.worldObj;
        ISpecialCropHandler baseHandler = SpecialCropManager.getBlockCropHandler(world.getBlock(x, y - 1, z));
        if (baseHandler != null) {
            return baseHandler.canPlant(maid, x, y, z, seed);
        }
        // Compatibility: seed-only extensions retain their gate when no base handler exists.
        ISpecialCropHandler handler = seed == null ? null : SpecialCropManager.getItemSeedHandler(seed.getItem());
        if (handler != null) {
            return handler.canPlant(maid, x, y, z, seed);
        }
        if (!EntityAIMaidFarm.canReplaceForPlanting(world, x, y, z)) {
            return false;
        }
        Block plant = getPlant(maid, seed, x, y, z);
        if (plant == null || plant == Blocks.air) {
            return false;
        }
        Block soil = world.getBlock(x, y - 1, z);
        return soil.canSustainPlant(world, x, y - 1, z, ForgeDirection.UP, (IPlantable) seed.getItem());
    }

    @Override
    public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        plantAtWorkSite(maid, x, y, z, seed);
    }

    @Override
    public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        if (!canPlant(maid, x, y, z, seed)) {
            return 0;
        }
        ISpecialCropHandler handler = seed == null ? null : SpecialCropManager.getItemSeedHandler(seed.getItem());
        if (handler != null) {
            return handler.plantAtWorkSite(maid, x, y, z, seed);
        }
        // Validate the default item and plant at the final placement position after UP redirection.
        return MaidBlockPlacement.plant(maid.worldObj, x, y, z, seed);
    }

    @Override
    public double getCloseEnoughDist() {
        return 2.5D;
    }

    private static boolean isDestroyMode(EntityMaid maid) {
        ItemStack held = maid.getHeldItem();
        return held != null && held.getItem() instanceof ItemHoe;
    }

    private static Block getPlant(EntityMaid maid, ItemStack seed, int x, int y, int z) {
        if (seed == null || seed.stackSize <= 0 || !(seed.getItem() instanceof IPlantable)) {
            return null;
        }
        return ((IPlantable) seed.getItem()).getPlant(maid.worldObj, x, y, z);
    }
}
