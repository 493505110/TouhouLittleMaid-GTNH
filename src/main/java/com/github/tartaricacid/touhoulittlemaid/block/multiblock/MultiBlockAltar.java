package com.github.tartaricacid.touhoulittlemaid.block.multiblock;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMultiBlock;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;

/**
 * PORT: upstream {@code block/multiblock/MultiBlockAltar.java}. The four
 * orientation templates are baked from the south footprint parsed out of
 * {@code data/touhou_little_maid/structures/altar_*.nbt} and rotated at load
 * time; see {@link MultiBlockStructure} for why no NBT template is used.
 */
public final class MultiBlockAltar implements IMultiBlock {

    private static final int[][] BASE_TORII = { { 2, 0, 0 }, { 5, 0, 0 }, { 2, 1, 0 }, { 5, 1, 0 }, { 2, 2, 0 },
        { 5, 2, 0 }, { 1, 3, 0 }, { 2, 3, 0 }, { 3, 3, 0 }, { 4, 3, 0 }, { 5, 3, 0 }, { 6, 3, 0 }, { 2, 4, 0 },
        { 5, 4, 0 }, { 1, 5, 0 }, { 2, 5, 0 }, { 3, 5, 0 }, { 4, 5, 0 }, { 5, 5, 0 }, { 6, 5, 0 } };

    private static final int[][] BASE_PILLAR = { { 0, 0, 2 }, { 7, 0, 2 }, { 0, 1, 2 }, { 7, 1, 2 }, { 0, 2, 2 },
        { 7, 2, 2 }, { 0, 0, 5 }, { 7, 0, 5 }, { 0, 1, 5 }, { 7, 1, 5 }, { 0, 2, 5 }, { 7, 2, 5 }, { 2, 0, 7 },
        { 5, 0, 7 }, { 2, 1, 7 }, { 5, 1, 7 }, { 2, 2, 7 }, { 5, 2, 7 } };

    private static final MultiBlockStructure BASE = createBase();
    private static final MultiBlockStructure NORTH_STRUCTURE = BASE;
    private static final MultiBlockStructure EAST_STRUCTURE = BASE.rotateY(1);
    private static final MultiBlockStructure SOUTH_STRUCTURE = BASE.rotateY(2);
    private static final MultiBlockStructure WEST_STRUCTURE = BASE.rotateY(3);

    /** Offsets from the clicked torii block to the structure origin. */
    private static final int[] NORTH_OFFSET = { -4, -3, 0 };
    private static final int[] SOUTH_OFFSET = { -3, -3, -7 };
    private static final int[] EAST_OFFSET = { -7, -3, -4 };
    private static final int[] WEST_OFFSET = { 0, -3, -3 };

    private static MultiBlockStructure createBase() {
        MultiBlockStructure structure = new MultiBlockStructure(8, 6, 8);
        for (int[] pos : BASE_TORII) {
            structure.set(pos[0], pos[1], pos[2], MultiBlockStructure.TORII);
        }
        for (int[] pos : BASE_PILLAR) {
            structure.set(pos[0], pos[1], pos[2], MultiBlockStructure.PILLAR);
        }
        return structure;
    }

    @Override
    public boolean isCoreBlock(Block block, int metadata) {
        return block == Blocks.wool && metadata == 14;
    }

    @Override
    public boolean directionIsSuitable(ForgeDirection direction) {
        return direction != ForgeDirection.UNKNOWN && direction != ForgeDirection.UP
            && direction != ForgeDirection.DOWN;
    }

    @Override
    public int[] getCenterOffset(ForgeDirection direction) {
        switch (direction) {
            case NORTH:
                return NORTH_OFFSET;
            case SOUTH:
                return SOUTH_OFFSET;
            case EAST:
                return EAST_OFFSET;
            case WEST:
                return WEST_OFFSET;
            default:
                return NORTH_OFFSET;
        }
    }

    @Override
    public MultiBlockStructure getStructure(ForgeDirection direction) {
        switch (direction) {
            case SOUTH:
                return SOUTH_STRUCTURE;
            case EAST:
                return EAST_STRUCTURE;
            case WEST:
                return WEST_STRUCTURE;
            default:
                return NORTH_STRUCTURE;
        }
    }

    @Override
    public boolean isMatch(World world, int x, int y, int z, ForgeDirection direction, MultiBlockStructure structure) {
        for (int dx = 0; dx < structure.getSizeX(); dx++) {
            for (int dy = 0; dy < structure.getSizeY(); dy++) {
                for (int dz = 0; dz < structure.getSizeZ(); dz++) {
                    int cell = structure.get(dx, dy, dz);
                    if (cell == MultiBlockStructure.EMPTY) {
                        continue;
                    }
                    int wx = x + dx;
                    int wy = y + dy;
                    int wz = z + dz;
                    if (cell == MultiBlockStructure.PILLAR) {
                        // Upstream tag: #minecraft:logs.
                        if (!world.getBlock(wx, wy, wz)
                            .isWood(world, wx, wy, wz)) {
                            return false;
                        }
                    } else if (cell == MultiBlockStructure.TORII) {
                        // Upstream tag: red wool (plus optional red concrete,
                        // which 1.7.10 does not have).
                        if (world.getBlock(wx, wy, wz) != Blocks.wool || world.getBlockMetadata(wx, wy, wz) != 14) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    @Override
    public void build(World world, int x, int y, int z, ForgeDirection direction, MultiBlockStructure structure) {
        int[] offset = getCenterOffset(direction);
        int coreX = x - offset[0];
        int coreY = y - offset[1];
        int coreZ = z - offset[2];

        int size = 0;
        int placeSize = 0;
        for (int dx = 0; dx < structure.getSizeX(); dx++) {
            for (int dy = 0; dy < structure.getSizeY(); dy++) {
                for (int dz = 0; dz < structure.getSizeZ(); dz++) {
                    int cell = structure.get(dx, dy, dz);
                    if (cell == MultiBlockStructure.EMPTY) {
                        continue;
                    }
                    size++;
                    if (dy == 2 && cell == MultiBlockStructure.PILLAR) {
                        placeSize++;
                    }
                }
            }
        }

        int[] blockPosList = new int[size * 3];
        int[] canPlaceItemPosList = new int[placeSize * 3];
        int blockIndex = 0;
        int placeIndex = 0;
        for (int dx = 0; dx < structure.getSizeX(); dx++) {
            for (int dy = 0; dy < structure.getSizeY(); dy++) {
                for (int dz = 0; dz < structure.getSizeZ(); dz++) {
                    int cell = structure.get(dx, dy, dz);
                    if (cell == MultiBlockStructure.EMPTY) {
                        continue;
                    }
                    int wx = x + dx;
                    int wy = y + dy;
                    int wz = z + dz;
                    blockPosList[blockIndex++] = wx;
                    blockPosList[blockIndex++] = wy;
                    blockPosList[blockIndex++] = wz;
                    if (dy == 2 && cell == MultiBlockStructure.PILLAR) {
                        canPlaceItemPosList[placeIndex++] = wx;
                        canPlaceItemPosList[placeIndex++] = wy;
                        canPlaceItemPosList[placeIndex++] = wz;
                    }
                }
            }
        }

        for (int i = 0; i < size; i++) {
            int wx = blockPosList[i * 3];
            int wy = blockPosList[i * 3 + 1];
            int wz = blockPosList[i * 3 + 2];
            Block oldBlock = world.getBlock(wx, wy, wz);
            int oldMeta = world.getBlockMetadata(wx, wy, wz);
            boolean canPlaceItem = wy - y == 2 && structure.get(wx - x, wy - y, wz - z) == MultiBlockStructure.PILLAR;
            world.setBlock(wx, wy, wz, ModBlocks.ALTAR, 0, 3);
            TileEntity tile = world.getTileEntity(wx, wy, wz);
            if (tile instanceof TileEntityAltar) {
                ((TileEntityAltar) tile).setForgeData(
                    oldBlock,
                    oldMeta,
                    wx == coreX && wy == coreY && wz == coreZ,
                    canPlaceItem,
                    direction.ordinal(),
                    blockPosList,
                    canPlaceItemPosList);
            }
        }
    }
}
