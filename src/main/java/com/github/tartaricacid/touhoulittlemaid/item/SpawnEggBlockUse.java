package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

// PORT: upstream SpawnEggItem#useOn / EntityType#getYOffset — native block collision boxes replace voxel shapes.
final class SpawnEggBlockUse {

    private SpawnEggBlockUse() {}

    static boolean use(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        Class<? extends Entity> defaultType) {
        if (stack.stackSize <= 0 || side < 0 || side > 5 || !player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        Block block = world.getBlock(x, y, z);
        if (block == Blocks.mob_spawner) {
            return SpawnEggSpawner.use(stack, player, world, x, y, z, side, defaultType);
        }
        List<AxisAlignedBB> clickedBoxes = new ArrayList<>();
        block.addCollisionBoxesToList(
            world,
            x,
            y,
            z,
            AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 2, z + 1),
            clickedBoxes,
            null);
        boolean adjacent = !clickedBoxes.isEmpty();
        if (adjacent) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            x += direction.offsetX;
            y += direction.offsetY;
            z += direction.offsetZ;
        }
        if (!player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        Entity entity = SpawnEggEntityData.create(stack, world, defaultType);
        if (entity == null) {
            return false;
        }
        SpawnEggEntityData.position(entity, world, x, y, z, true, adjacent && side == 1);
        SpawnEggEntityData.initialize(entity);
        SpawnEggEntityData.configure(entity, stack, player);
        // EntityType#spawn returns a constructed entity even if Forge cancels its insertion.
        world.spawnEntityInWorld(entity);
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return true;
    }
}
