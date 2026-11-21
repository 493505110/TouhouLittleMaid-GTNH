package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;

/**
 * PORT: upstream {@code item/ItemFairySpawnEgg.java} (a Forge spawn egg).
 * 1.7.10 has no data-driven spawn eggs, so this is a plain item.
 */
public class ItemFairySpawnEgg extends Item {

    public ItemFairySpawnEgg() {
        setMaxStackSize(64);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.fairy_spawn_egg");
        setTextureName(TouhouLittleMaid.MOD_ID + ":fairy_spawn_egg");
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        Block block = world.getBlock(x, y, z);
        if (!block.isReplaceable(world, x, y, z)) {
            ++y;
        }
        EntityFairy fairy = new EntityFairy(world);
        fairy.setPosition(x + 0.5D, y, z + 0.5D);
        if (!world.checkNoEntityCollision(fairy.boundingBox)
            || !world.getCollidingBoundingBoxes(fairy, fairy.boundingBox)
                .isEmpty()) {
            return false;
        }
        world.spawnEntityInWorld(fairy);
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return true;
    }
}
