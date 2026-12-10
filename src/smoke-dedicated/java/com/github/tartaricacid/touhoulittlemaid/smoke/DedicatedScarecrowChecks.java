// MIT. Native release item placement must align its asymmetric collision and world rays with player yaw.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;

public final class DedicatedScarecrowChecks {

    private static final int X = 704, Y = 100, Z = 704;
    private static final int[] FACING = { 1, 2, 0, 3 };
    private static final double[][] UPPER = { { 4, 2.5, 12, 8.5 }, { 7.5, 4, 13.5, 12 }, { 4, 7.5, 12, 13.5 },
        { 2.5, 4, 8.5, 12 } };

    public void check(WorldServer world, EntityPlayerMP player) {
        ItemStack previous = player.inventory.getStackInSlot(0);
        int previousSlot = player.inventory.currentItem;
        WorldSettings.GameType previousType = player.theItemInWorldManager.getGameType();
        double previousX = player.posX, previousY = player.posY, previousZ = player.posZ;
        float previousYaw = player.rotationYaw;
        world.theChunkProviderServer.loadChunk(X >> 4, Z >> 4);
        try {
            player.inventory.currentItem = 0;
            player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
            for (int yaw = 0; yaw < 4; yaw++) {
                int x = X + yaw * 3;
                world.setBlockToAir(x, Y, Z);
                world.setBlockToAir(x, Y + 1, Z);
                world.setBlock(x, Y - 1, Z, Blocks.stone, 0, 2);
                player.setPosition(x + .5, Y, Z - 3);
                player.rotationYaw = yaw * 90;
                ItemStack stack = new ItemStack(ModBlocks.SCARECROW);
                player.inventory.setInventorySlotContents(0, stack);
                require(
                    player.theItemInWorldManager
                        .activateBlockOrUseItem(player, world, stack, x, Y - 1, Z, 1, .5F, 1, .5F),
                    "release native ItemBlock places scarecrow yaw=" + yaw);
                require(stack.stackSize == 0, "release native survival placement consumes its item");
                require(
                    world.getBlock(x, Y, Z) == ModBlocks.SCARECROW && world.getBlock(x, Y + 1, Z) == ModBlocks.SCARECROW
                        && world.getBlockMetadata(x, Y, Z) == FACING[yaw]
                        && world.getBlockMetadata(x, Y + 1, Z) == (FACING[yaw] | 8),
                    "release both scarecrow halves face the player's actual yaw=" + yaw);
                double[] r = UPPER[yaw];
                AxisAlignedBB box = ModBlocks.SCARECROW.getCollisionBoundingBoxFromPool(world, x, Y + 1, Z);
                require(
                    close(box.minX, x + r[0] / 16) && close(box.minZ, Z + r[1] / 16)
                        && close(box.maxX, x + r[2] / 16)
                        && close(box.maxZ, Z + r[3] / 16),
                    "release placed upper collision matches player direction");
                double cx = (r[0] + r[2]) / 32, cz = (r[1] + r[3]) / 32;
                require(
                    world.func_147461_a(
                        AxisAlignedBB
                            .getBoundingBox(x + cx - .01, Y + 1.1, Z + cz - .01, x + cx + .01, Y + 1.2, Z + cz + .01))
                        .size() == 1,
                    "release World collision scan sees the occupied upper side");
                MovingObjectPosition hit = world.rayTraceBlocks(
                    Vec3.createVectorHelper(x + cx, Y + 2, Z + cz),
                    Vec3.createVectorHelper(x + cx, Y + 1.01, Z + cz));
                require(
                    hit != null && hit.blockY == Y + 1 && close(hit.hitVec.yCoord, Y + 1 + 7.5 / 16),
                    "release world ray selects the placed upper shape");
                double ox = 1 - cx, oz = 1 - cz;
                require(
                    world.func_147461_a(
                        AxisAlignedBB
                            .getBoundingBox(x + ox - .01, Y + 1.1, Z + oz - .01, x + ox + .01, Y + 1.2, Z + oz + .01))
                        .isEmpty(),
                    "release opposite upper side has no collision");
                require(
                    world.rayTraceBlocks(
                        Vec3.createVectorHelper(x + ox, Y + 1.3, Z + oz),
                        Vec3.createVectorHelper(x + ox, Y + 1.05, Z + oz)) == null,
                    "release opposite upper side leaves world rays open");
            }
            System.out
                .println("DEDICATED_SCARECROW_FACING_PASS directions=4 nativeItemBlock=true collision=true ray=true");
        } finally {
            for (int yaw = 0; yaw < 4; yaw++) {
                int x = X + yaw * 3;
                world.setBlockToAir(x, Y, Z);
                world.setBlockToAir(x, Y + 1, Z);
                world.setBlockToAir(x, Y - 1, Z);
            }
            player.inventory.setInventorySlotContents(0, previous);
            player.inventory.currentItem = previousSlot;
            player.theItemInWorldManager.setGameType(previousType);
            player.setPosition(previousX, previousY, previousZ);
            player.rotationYaw = previousYaw;
        }
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) < .00001;
    }

    private static void require(boolean condition, String message) {
        DedicatedAcceptanceSmoke.require(condition, message);
    }
}
