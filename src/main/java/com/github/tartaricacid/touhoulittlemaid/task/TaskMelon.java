package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Direction;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.compat.tconstruct.TConstructHarvestCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ToolDurability;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskMelon} (harvests both melons and pumpkins).
 *
 * <p>
 * 1.20 checks for an adjacent attached stem, regardless of its facing.
 * 1.7.10 uses the mature stem metadata next to the fruit instead.
 * </p>
 */
public class TaskMelon implements IFarmTask {

    public static final String ID = "touhou_little_maid:melon";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.melon);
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
    public List<Condition> getConditions(EntityMaid maid) {
        return List.of(new Condition("has_silk_touch", true));
    }

    @Override
    public boolean isSeed(EntityMaid maid, ItemStack stack) {
        return false;
    }

    @Override
    public boolean canHarvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        Block stem;
        if (block == Blocks.melon_block) {
            stem = Blocks.melon_stem;
        } else if (block == Blocks.pumpkin) {
            stem = Blocks.pumpkin_stem;
        } else {
            return false;
        }
        for (int direction = 0; direction < 4; direction++) {
            int stemX = x + Direction.offsetX[direction];
            int stemZ = z + Direction.offsetZ[direction];
            if (world.getBlock(stemX, y, stemZ) == stem && world.getBlockMetadata(stemX, y, stemZ) >= 7) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        ItemStack tool = maid.getHeldItem();
        boolean tinkers = TConstructHarvestCompat.isTool(tool);
        if (block == Blocks.melon_block
            && (!tinkers || TConstructHarvestCompat.canUse(tool, block, world.getBlockMetadata(x, y, z)))
            && EnchantmentHelper.getEnchantmentLevel(Enchantment.silkTouch.effectId, tool) > 0) {
            int metadata = world.getBlockMetadata(x, y, z);
            if (world.setBlockToAir(x, y, z)) {
                world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) | (metadata << 12));
                if (!tinkers) {
                    ToolDurability.hurtAndBreak(tool, 1, maid);
                }
                MaidInventory inventory = maid.getMaidInventory();
                if (tool.stackSize <= 0 && maid.getHeldItem() == tool) {
                    inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, null);
                }
                if (!world.isRemote && world.getGameRules()
                    .getGameRuleBooleanValue("doTileDrops") && !world.restoringBlockSnapshots) {
                    EntityItem drop = new EntityItem(
                        world,
                        x + 0.5D,
                        y + 0.5D,
                        z + 0.5D,
                        new ItemStack(Blocks.melon_block));
                    drop.delayBeforeCanPickup = 10;
                    world.spawnEntityInWorld(drop);
                }
            }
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
        return 1.5D;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFarm(maid, this, true);
    }
}
