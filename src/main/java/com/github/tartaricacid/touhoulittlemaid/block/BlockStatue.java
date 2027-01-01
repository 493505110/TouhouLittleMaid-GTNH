package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityStatue;

/**
 * PORT: upstream {@code block/BlockStatue.java}. Statues are rendered entirely
 * by {@link com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityStatueRenderer}
 * and have no item form upstream (the chisel creates them from clay).
 *
 * <p>
 * Upstream stores the tiny flag in a {@code BooleanProperty}; 1.7.10 puts it
 * in metadata bit 0.
 * </p>
 */
public class BlockStatue extends Block {

    public static final int META_TINY = 1;

    public BlockStatue() {
        super(Material.clay);
        setBlockName("touhou_little_maid.statue");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":statue");
        setHardness(1.0F);
        setResistance(ModBlocks.legacyResistance(2.0F));
        setStepSound(Block.soundTypeGravel);
        setTickRandomly(true);
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getRenderType() {
        return -1;
    }

    /** PORT: upstream BlockStatue#isPathfindable always returns false. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityStatue();
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityStatue) {
            int[] blocks = ((TileEntityStatue) tile).getAllBlocks();
            for (int i = 0; i + 2 < blocks.length; i += 3) {
                int bx = blocks[i];
                int by = blocks[i + 1];
                int bz = blocks[i + 2];
                if ((bx == x && by == y && bz == z) || world.getBlock(bx, by, bz) != this) {
                    continue;
                }
                // PORT: upstream BlockStatue#restoreClayBlock retains the unbroken clay volume.
                world.setBlock(bx, by, bz, Blocks.clay, 0, 3);
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public int quantityDropped(Random random) {
        // No hidden statue ItemBlock from explosions; player harvest returns clay explicitly below.
        return 0;
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        // Upstream drops one clay block; the statue item itself is not an item.
        if (!player.capabilities.isCreativeMode) {
            dropBlockAsItem(world, x, y, z, new ItemStack(Blocks.clay));
        }
    }

    /**
     * PORT: upstream {@code randomTick}. A tiny statue standing on fire is
     * baked into a garage kit.
     */
    @Override
    public void updateTick(World world, int x, int y, int z, Random rand) {
        super.updateTick(world, x, y, z, rand);
        if (world.getBlockMetadata(x, y, z) != META_TINY || world.getBlock(x, y - 1, z) != Blocks.fire) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityStatue)) {
            return;
        }
        TileEntityStatue statue = (TileEntityStatue) tile;
        NBTTagCompound data = statue.getExtraMaidData();
        int facing = statue.getFacing();
        world.setBlock(x, y, z, ModBlocks.GARAGE_KIT, 0, 3);
        TileEntity newTile = world.getTileEntity(x, y, z);
        if (newTile instanceof TileEntityGarageKit) {
            ((TileEntityGarageKit) newTile).setData(facing, data);
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 0.5F, 2.5F);
    }
}
