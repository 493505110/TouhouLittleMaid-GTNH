package com.github.tartaricacid.touhoulittlemaid.block;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBookshelf;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy;

/**
 * PORT: upstream {@code BlockBookshelf}. Voxel shape (1,0,1)-(15,5,15).
 */
public class BlockBookshelf extends BlockJoy {

    public BlockBookshelf() {
        setBlockName("touhou_little_maid.bookshelf");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":bookshelf");
        setBlockBounds(1.0F / 16.0F, 0.0F, 1.0F / 16.0F, 15.0F / 16.0F, 5.0F / 16.0F, 15.0F / 16.0F);
    }

    @Override
    protected double sitY() {
        return 0.375D;
    }

    @Override
    protected String getTypeName() {
        return "BookShelf";
    }

    @Override
    protected int sitYRot() {
        return -90;
    }

    @Override
    protected TileEntityJoy newTileEntity() {
        return new TileEntityBookshelf();
    }
}
