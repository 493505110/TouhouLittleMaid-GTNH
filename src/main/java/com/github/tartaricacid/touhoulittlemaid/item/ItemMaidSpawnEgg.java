package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream registers {@code maid_spawn_egg} as a Forge
 * {@code ForgeSpawnEggItem}. 1.7.10 has no data-driven spawn eggs, so this is
 * a plain item that spawns an ownerless maid (the player still has to tame it).
 */
public class ItemMaidSpawnEgg extends Item {

    public ItemMaidSpawnEgg() {
        setMaxStackSize(64);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.maid_spawn_egg");
        setTextureName(TouhouLittleMaid.MOD_ID + ":maid_spawn_egg");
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
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x + 0.5D, y, z + 0.5D);
        if (!world.checkNoEntityCollision(maid.boundingBox) || !world.getCollidingBoundingBoxes(maid, maid.boundingBox)
            .isEmpty()) {
            return false;
        }
        world.spawnEntityInWorld(maid);
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return true;
    }
}
