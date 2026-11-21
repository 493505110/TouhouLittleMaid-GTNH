package com.github.tartaricacid.touhoulittlemaid.block;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityComputer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy;

/**
 * PORT: upstream {@code BlockComputer}. 1.7.10 has a single AABB per block
 * instead of a composite VoxelShape, so the box covers the full 16x14
 * footprint.
 */
public class BlockComputer extends BlockJoy {

    public BlockComputer() {
        setBlockName("touhou_little_maid.computer");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":computer");
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 14.0F / 16.0F, 1.0F);
    }

    @Override
    protected double sitY() {
        return 1.0D;
    }

    @Override
    protected String getTypeName() {
        return "Computer";
    }

    @Override
    protected int sitYRot() {
        return 180;
    }

    @Override
    protected TileEntityJoy newTileEntity() {
        return new TileEntityComputer();
    }
}
