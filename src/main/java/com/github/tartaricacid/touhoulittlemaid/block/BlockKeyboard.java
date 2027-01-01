package com.github.tartaricacid.touhoulittlemaid.block;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityKeyboard;

/**
 * PORT: upstream {@code BlockKeyboard}. Voxel shape (4,0,4)-(12,10,12).
 */
public class BlockKeyboard extends BlockJoy {

    public BlockKeyboard() {
        setBlockName("touhou_little_maid.keyboard");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":keyboard");
        setBlockBounds(4.0F / 16.0F, 0.0F, 4.0F / 16.0F, 12.0F / 16.0F, 10.0F / 16.0F, 12.0F / 16.0F);
    }

    @Override
    protected double sitY() {
        return 0.625D;
    }

    @Override
    protected String getTypeName() {
        return "Keyboard";
    }

    @Override
    protected int sitYRot() {
        return 0;
    }

    @Override
    protected TileEntityJoy newTileEntity() {
        return new TileEntityKeyboard();
    }
}
