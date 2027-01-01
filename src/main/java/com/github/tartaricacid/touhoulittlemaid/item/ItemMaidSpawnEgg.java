package com.github.tartaricacid.touhoulittlemaid.item;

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
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        return SpawnEggLiquid.use(stack, world, player, getMovingObjectPositionFromPlayer(world, player, true));
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        return SpawnEggBlockUse.use(stack, player, world, x, y, z, side, EntityMaid.class);
    }
}
