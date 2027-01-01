package com.github.tartaricacid.touhoulittlemaid.api.block;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code api/block/IMultiBlock.java}. 1.20 passes a
 * {@code BlockState} and a {@code StructureTemplate}; 1.7.10 has neither, so
 * the single block is described by {@code (Block, metadata)} and the structure
 * by a {@link MultiBlockStructure} grid.
 */
public interface IMultiBlock {

    /**
     * Whether the clicked block can trigger this structure.
     */
    boolean isCoreBlock(Block block, int metadata);

    /**
     * Whether the given horizontal direction may be used to trigger the build.
     */
    boolean directionIsSuitable(ForgeDirection direction);

    /**
     * Offset from the clicked core block to the structure origin
     * {@code {x, y, z}}.
     */
    int[] getCenterOffset(ForgeDirection direction);

    MultiBlockStructure getStructure(ForgeDirection direction);

    /**
     * Checks that every structure cell matches the required world block.
     *
     * @param x structure origin
     */
    boolean isMatch(World world, int x, int y, int z, ForgeDirection direction, MultiBlockStructure structure);

    /**
     * Replaces the matched cells with this multiblock's own block.
     *
     * @param x structure origin
     */
    void build(World world, int x, int y, int z, ForgeDirection direction, MultiBlockStructure structure);

    /** Client-side render hint used by structure renderers. */
    @SideOnly(Side.CLIENT)
    default boolean shouldRenderOffScreen() {
        return false;
    }
}
