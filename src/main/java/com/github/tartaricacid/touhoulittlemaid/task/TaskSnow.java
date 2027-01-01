package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.block.BlockSnow;
import net.minecraft.init.Items;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.compat.tconstruct.TConstructHarvestCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ToolDurability;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

// PORT: upstream entity/task/TaskSnow — snow layers use metadata and ItemSpade in 1.7.10.
public class TaskSnow implements IFarmTask {

    @Override
    public String getId() {
        return "touhou_little_maid:snow";
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.snowball);
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.environmentSound(maid, "mode.snow", 0.5F);
    }

    @Override
    public boolean isSeed(EntityMaid maid, ItemStack stack) {
        return false;
    }

    @Override
    public boolean canHarvest(EntityMaid maid, int x, int y, int z) {
        return maid.worldObj.getBlock(x, y, z) instanceof BlockSnow;
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z) {
        if (!canHarvest(maid, x, y, z)) {
            return;
        }
        ItemStack tool = maid.getHeldItem();
        boolean hasShovel = tool != null && tool.stackSize > 0 && tool.getItem() instanceof ItemSpade;
        boolean collect = hasShovel || TConstructHarvestCompat
            .canUse(tool, maid.worldObj.getBlock(x, y, z), maid.worldObj.getBlockMetadata(x, y, z));
        if (EntityAIMaidFarm.removeBlock(maid, x, y, z, collect) && hasShovel) {
            ToolDurability.hurtAndBreak(tool, 1, maid);
            if (tool.stackSize <= 0 && maid.getHeldItem() == tool) {
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
            }
        }
    }

    @Override
    public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        return false;
    }

    @Override
    public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {}
}
