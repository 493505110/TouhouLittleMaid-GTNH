package com.github.tartaricacid.touhoulittlemaid.client.renderer.block;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.world.IBlockAccess;

import com.github.tartaricacid.touhoulittlemaid.block.BlockScarecrow;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;

/** Draws the fox statue in the chunk mesh using its existing block texture. */
public class ScarecrowRenderer implements ISimpleBlockRenderingHandler {

    private static final int[][] BASE = { { 1, 0, 1, 15, 2, 15 }, { 3, 2, 3, 13, 4, 13 }, { 5, 4, 5, 11, 16, 11 },
        { 3, 4, 4, 5, 10, 9 }, { 11, 4, 4, 13, 10, 9 }, { 6, 5, 11, 11, 9, 14 }, { 8, 9, 12, 12, 13, 14 } };
    private static final int[][] HEAD = { { 4, 0, 4, 12, 6, 12 }, { 6, 1, 1, 10, 4, 4 }, { 4, 6, 6, 6, 8, 10 },
        { 10, 6, 6, 12, 8, 10 } };

    @Override
    public void renderInventoryBlock(Block block, int meta, int modelId, RenderBlocks renderer) {}

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        int meta = world.getBlockMetadata(x, y, z);
        boolean rendered = false;
        for (int[] box : (meta & 8) == 0 ? BASE : HEAD) {
            setBounds(renderer, box, meta & 3);
            rendered |= renderer.renderStandardBlock(block, x, y, z);
        }
        renderer.setRenderBounds(0, 0, 0, 1, 1, 1);
        return rendered;
    }

    private static void setBounds(RenderBlocks renderer, int[] box, int facing) {
        double x1 = box[0] / 16.0D;
        double y1 = box[1] / 16.0D;
        double z1 = box[2] / 16.0D;
        double x2 = box[3] / 16.0D;
        double y2 = box[4] / 16.0D;
        double z2 = box[5] / 16.0D;
        switch (facing) {
            case 1 -> renderer.setRenderBounds(1 - x2, y1, 1 - z2, 1 - x1, y2, 1 - z1);
            case 2 -> renderer.setRenderBounds(z1, y1, 1 - x2, z2, y2, 1 - x1);
            case 3 -> renderer.setRenderBounds(1 - z2, y1, x1, 1 - z1, y2, x2);
            default -> renderer.setRenderBounds(x1, y1, z1, x2, y2, z2);
        }
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return false;
    }

    @Override
    public int getRenderId() {
        return BlockScarecrow.renderId;
    }
}
