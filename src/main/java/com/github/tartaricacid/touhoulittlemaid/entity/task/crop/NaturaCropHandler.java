package com.github.tartaricacid.touhoulittlemaid.entity.task.crop;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.task.ISpecialCropHandler;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.MaidBlockPlacement;

/** MIT. Natura 2.8.24 CropBlock shares metadata 0..3 (barley) and 4..8 (cotton). */
final class NaturaCropHandler implements ISpecialCropHandler {

    private final Item produce;

    NaturaCropHandler(Item produce) {
        this.produce = produce;
    }

    @Override
    public boolean isSeed(EntityMaid maid, ItemStack stack) {
        return stack.stackSize > 0 && (stack.getItemDamage() == 0 || stack.getItemDamage() == 1);
    }

    @Override
    public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        plantAtWorkSite(maid, x, y, z, seed);
    }

    @Override
    public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        if (!isSeed(maid, seed) || !canPlant(maid, x, y, z, seed)) {
            return 0;
        }
        return MaidBlockPlacement.plant(maid.worldObj, x, y, z, seed, seed.getItemDamage() * 4);
    }

    @Override
    public boolean canHarvest(EntityMaid maid, int x, int y, int z, Block crop, int metadata) {
        return metadata == 3 || metadata == 8;
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z, Block crop, int metadata, boolean destroyMode) {
        if (!canHarvest(maid, x, y, z, crop, metadata)) {
            return;
        }
        if (destroyMode) {
            EntityAIMaidFarm.breakBlockIntoInventory(maid, x, y, z);
            return;
        }
        World world = maid.worldObj;
        // Natura's right-click harvest picks one cotton and leaves the plant at stage 6.
        List<ItemStack> drops = metadata == 8 ? List.of(new ItemStack(this.produce, 1, 3))
            : crop.getDrops(world, x, y, z, metadata, EnchantmentHelper.getFortuneModifier(maid));
        if (world.setBlockMetadataWithNotify(x, y, z, metadata == 8 ? 6 : 0, 3)) {
            world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(crop) | (metadata << 12));
            EntityAIMaidFarm.storeDrops(maid, x, y, z, drops);
        }
    }
}
