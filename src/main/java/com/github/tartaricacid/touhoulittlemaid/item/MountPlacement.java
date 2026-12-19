package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

// PORT: upstream ItemChair / ItemBroom — BlockPlaceContext checks a different cell from EntityType.create.
final class MountPlacement {

    private MountPlacement() {}

    static boolean prepare(Entity mount, EntityPlayer player, ItemStack stack, int x, int y, int z, int side) {
        World world = mount.worldObj;
        ForgeDirection face = world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z) ? ForgeDirection.UNKNOWN : ForgeDirection.getOrientation(side);
        int checkX = x + face.offsetX;
        int checkY = y + face.offsetY;
        int checkZ = z + face.offsetZ;
        if (!player.canPlayerEdit(checkX, checkY, checkZ, side, stack)) {
            return false;
        }
        mount.setPosition(checkX + 0.5D, checkY, checkZ + 0.5D);
        if (!world.getCollidingBoundingBoxes(mount, mount.boundingBox)
            .isEmpty()
            || !world.getEntitiesWithinAABBExcludingEntity(null, mount.boundingBox)
                .isEmpty()) {
            return false;
        }
        if (!world.isRemote) {
            // EntityType.getYOffset(true): sweep down from above the original block, including the block below it.
            mount.setPosition(x + 0.5D, y + 1.0D, z + 0.5D);
            AxisAlignedBB column = AxisAlignedBB.getBoundingBox(x, y - 1, z, x + 1, y + 1, z + 1);
            double dy = -2.0D;
            for (AxisAlignedBB block : world.func_147461_a(column)) {
                dy = block.calculateYOffset(mount.boundingBox, dy);
            }
            mount.setPosition(x + 0.5D, y + 1.0D + dy, z + 0.5D);
        }
        return true;
    }
}
