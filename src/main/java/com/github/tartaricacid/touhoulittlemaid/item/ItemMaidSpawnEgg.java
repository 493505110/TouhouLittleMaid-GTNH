package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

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
        if (side < 0 || side > 5 || !player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        Block block = world.getBlock(x, y, z);
        if (block == Blocks.mob_spawner) {
            return SpawnEggSpawner.use(stack, player, world, x, y, z, side, EntityMaid.class);
        }
        if (!block.isReplaceable(world, x, y, z)) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            x += direction.offsetX;
            y += direction.offsetY;
            z += direction.offsetZ;
        }
        if (!player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        Entity maid = SpawnEggEntityData.create(stack, world, EntityMaid.class);
        if (maid == null) {
            return false;
        }
        maid.setPosition(x + 0.5D, y, z + 0.5D);
        if (maid instanceof EntityLivingBase && (!world.checkNoEntityCollision(maid.boundingBox)
            || !world.getCollidingBoundingBoxes(maid, maid.boundingBox)
                .isEmpty())) {
            return false;
        }
        SpawnEggEntityData.initialize(maid);
        SpawnEggEntityData.configure(maid, stack, player);
        if (!world.spawnEntityInWorld(maid)) {
            return false;
        }
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return true;
    }
}
