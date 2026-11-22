package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskMelon} (harvests both melons and pumpkins).
 *
 * <p>
 * 1.20 has attached stem states; 1.7.10 keeps a fully grown {@code BlockStem}
 * next to the fruit instead, so a neighbour stem with metadata 7 marks the
 * fruit as grown. Silk touch drops the melon block itself, matching vanilla.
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
            int offsetX = net.minecraft.util.Direction.offsetX[direction];
            int offsetZ = net.minecraft.util.Direction.offsetZ[direction];
            int stemX = x + offsetX;
            int stemZ = z + offsetZ;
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
        if (block == Blocks.melon_block && EnchantmentHelper.getSilkTouchModifier(maid)) {
            world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) | (world.getBlockMetadata(x, y, z) << 12));
            world.setBlockToAir(x, y, z);
            EntityAIMaidFarm.storeDrops(maid, x, y, z, Collections.singletonList(new ItemStack(Blocks.melon_block)));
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
}
