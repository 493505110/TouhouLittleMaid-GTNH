package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.ScarecrowIndex;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

/**
 * PORT: upstream {@code block/BlockScarecrow}. The 1.20 double block uses
 * {@code DoubleBlockHalf} in a BlockState; 1.7.10 encodes it in metadata:
 * bit 3 is the upper half, bits 0-1 are the horizontal facing
 * (0=north, 1=south, 2=west, 3=east).
 *
 * <p>
 * Upstream also registers a POI type so the fairy maid avoids spawning near
 * it. 1.7.10 indexes scarecrows by loaded chunk.
 * </p>
 */
public class BlockScarecrow extends Block {

    private static final int UPPER_BIT = 8;
    public static int renderId;
    private IIcon lowerModelIcon;
    private IIcon upperModelIcon;

    public BlockScarecrow() {
        super(Material.wood);
        setHardness(0.2F);
        setStepSound(Block.soundTypeGrass);
        setCreativeTab(ModItems.TAB);
        setLightOpacity(0);
        setBlockName("touhou_little_maid.scarecrow");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":scarecrow");
    }

    @Override
    public int getRenderType() {
        return renderId;
    }

    @Override
    public int getRenderBlockPass() {
        return 1;
    }

    @Override
    public void registerBlockIcons(IIconRegister iconRegister) {
        super.registerBlockIcons(iconRegister);
        // The lower and upper model files intentionally reference the opposite-named texture.
        lowerModelIcon = iconRegister.registerIcon(TouhouLittleMaid.MOD_ID + ":scarecrow_upper");
        upperModelIcon = iconRegister.registerIcon(TouhouLittleMaid.MOD_ID + ":scarecrow_lower");
    }

    public IIcon getModelIcon(boolean upper) {
        return upper ? upperModelIcon : lowerModelIcon;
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
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int yawIndex = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        int[] facing = { 0, 3, 1, 2 };
        int meta = facing[yawIndex];
        if (y + 1 < world.getHeight() && world.getBlock(x, y + 1, z)
            .isReplaceable(world, x, y + 1, z)) {
            world.setBlock(x, y + 1, z, this, meta | UPPER_BIT, 2);
            world.setBlockMetadataWithNotify(x, y, z, meta, 2);
        } else {
            // No room for the upper half: undo the placement and drop the item.
            world.setBlockToAir(x, y, z);
            dropBlockAsItem(world, x, y, z, 0, 0);
        }
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        ScarecrowIndex.blockChanged(world, x, y, z, true);
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        ScarecrowIndex.blockChanged(world, x, y, z, false);
        // Remove the other half without spawning a second item.
        if ((meta & UPPER_BIT) == 0) {
            if (world.getBlock(x, y + 1, z) == this) {
                world.setBlockToAir(x, y + 1, z);
            }
        } else if (world.getBlock(x, y - 1, z) == this) {
            world.setBlockToAir(x, y - 1, z);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & UPPER_BIT) == 0) {
            // Upstream lower shape: 1..15 / 0..16 / 1..15.
            setBlockBounds(1.0F / 16.0F, 0.0F, 1.0F / 16.0F, 15.0F / 16.0F, 1.0F, 15.0F / 16.0F);
        } else {
            float minX = (meta & 3) == 2 ? 1.0F / 16.0F : 4.0F / 16.0F;
            float maxX = (meta & 3) == 3 ? 15.0F / 16.0F : 12.0F / 16.0F;
            float minZ = (meta & 3) == 0 ? 1.0F / 16.0F : 4.0F / 16.0F;
            float maxZ = (meta & 3) == 1 ? 15.0F / 16.0F : 12.0F / 16.0F;
            setBlockBounds(minX, 0.0F, minZ, maxX, 0.5F, maxZ);
        }
    }
}
